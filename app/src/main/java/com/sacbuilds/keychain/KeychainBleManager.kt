package com.sacbuilds.keychain

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Thread-safe singleton BLE GATT controller speaking the exact `keychain_ble.ino` protocol.
 * Uses a serialized coroutine write queue so chunked lyrics & canvas frames never collide.
 */
@SuppressLint("MissingPermission")
object KeychainBleManager {
    private const val TAG = "KeychainBLE"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var appCtx: Context
    private lateinit var prefs: KeychainPrefs
    private var initialized = false

    private var gatt: BluetoothGatt? = null
    private var cmdChar: BluetoothGattCharacteristic? = null
    private var stateChar: BluetoothGattCharacteristic? = null
    private var lyricsChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private var canvasChar: BluetoothGattCharacteristic? = null

    @Volatile
    private var negotiatedMtu = 23

    private data class WriteOp(
        val charUuid: UUID,
        val payload: ByteArray,
        val withResponse: Boolean = false
    )

    private val writeChannel = Channel<WriteOp>(capacity = 256)
    @Volatile
    private var pendingWriteAck: CompletableDeferred<Boolean>? = null

    private val _connStatus = MutableStateFlow(BleConnStatus.DISCONNECTED)
    val connStatus: StateFlow<BleConnStatus> = _connStatus.asStateFlow()

    private val _connectedName = MutableStateFlow("")
    val connectedName: StateFlow<String> = _connectedName.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val scannedDevices: StateFlow<List<ScannedDevice>> = _scannedDevices.asStateFlow()

    private val _state = MutableStateFlow(KeychainState())
    val state: StateFlow<KeychainState> = _state.asStateFlow()

    private val _telemetry = MutableStateFlow(TelemetryState())
    val telemetry: StateFlow<TelemetryState> = _telemetry.asStateFlow()

    private val _tools = MutableStateFlow(ToolTelemetry())
    val tools: StateFlow<ToolTelemetry> = _tools.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(listOf("Ready to pair with Keychain BLE."))
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private var activeScanCallback: ScanCallback? = null

    fun init(context: Context) {
        if (initialized) return
        appCtx = context.applicationContext
        prefs = KeychainPrefs(appCtx)
        initialized = true
        startWriteWorker()
    }

    fun isConnected(): Boolean = _connStatus.value == BleConnStatus.CONNECTED

    private fun adapter(): BluetoothAdapter? {
        val mgr = appCtx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return mgr?.adapter
    }

    fun log(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        Log.d(TAG, msg)
        _logs.update { (listOf("[$ts] $msg") + it).take(30) }
    }

    /** Starts scanning for nearby Keychain BLE units. */
    fun startScan() {
        val bt = adapter()
        if (bt == null || !bt.isEnabled) {
            log("Please turn on Bluetooth.")
            return
        }
        stopScan()
        _scannedDevices.value = emptyList()
        if (_connStatus.value == BleConnStatus.DISCONNECTED) {
            _connStatus.value = BleConnStatus.SCANNING
        }

        val scanner = bt.bluetoothLeScanner ?: return
        val seen = linkedMapOf<String, ScannedDevice>()

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val name = dev.name ?: result.scanRecord?.deviceName ?: ""
                val hasUuid = result.scanRecord?.serviceUuids
                    ?.contains(ParcelUuid(KeychainProtocol.SVC_UUID)) == true
                if (!hasUuid && !name.startsWith("Keychain", ignoreCase = true)) return

                val label = name.ifBlank { "Keychain (${dev.address.takeLast(5)})" }
                seen[dev.address] = ScannedDevice(label, dev.address, result.rssi)
                _scannedDevices.value = seen.values.sortedByDescending { it.rssi }
            }

            override fun onScanFailed(errorCode: Int) {
                log("BLE scan error: $errorCode")
                if (_connStatus.value == BleConnStatus.SCANNING) {
                    _connStatus.value = BleConnStatus.DISCONNECTED
                }
            }
        }
        activeScanCallback = cb

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(null, settings, cb)
            log("Scanning for Keychain BLE...")
        } catch (e: Exception) {
            log("Scan failed: ${e.message}")
        }
    }

    fun stopScan() {
        val cb = activeScanCallback ?: return
        activeScanCallback = null
        try {
            adapter()?.bluetoothLeScanner?.stopScan(cb)
        } catch (_: Exception) {
        }
        if (_connStatus.value == BleConnStatus.SCANNING) {
            _connStatus.value = BleConnStatus.DISCONNECTED
        }
    }

    /** Connects to a specific MAC address. Use autoConnect=true for background reconnect. */
    fun connectToMac(mac: String, displayName: String? = null, autoConnect: Boolean = false) {
        val bt = adapter()
        if (bt == null || !bt.isEnabled) {
            log("Bluetooth is OFF.")
            return
        }
        stopScan()
        try {
            val device = bt.getRemoteDevice(mac)
            prefs.lastDeviceMac = mac
            if (!displayName.isNullOrBlank()) prefs.lastDeviceName = displayName

            disconnectInternal(clearSaved = false)
            _connStatus.value = BleConnStatus.CONNECTING
            _connectedName.value = displayName ?: prefs.lastDeviceName
            log("${if (autoConnect) "Auto-reconnecting" else "Connecting"} to ${_connectedName.value}...")

            gatt = device.connectGatt(appCtx, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: Exception) {
            log("Connect failed: ${e.message}")
            _connStatus.value = BleConnStatus.DISCONNECTED
        }
    }

    /** Automatically reconnects in the background if a keychain was previously paired. */
    fun autoReconnectIfSaved() {
        if (!initialized) return
        if (_connStatus.value == BleConnStatus.CONNECTED || _connStatus.value == BleConnStatus.CONNECTING) return
        val mac = prefs.lastDeviceMac ?: return
        connectToMac(mac, prefs.lastDeviceName, autoConnect = true)
    }

    fun disconnect(forgetDevice: Boolean = false) {
        disconnectInternal(clearSaved = forgetDevice)
        _connStatus.value = BleConnStatus.DISCONNECTED
        log(if (forgetDevice) "Unpaired keychain." else "Disconnected.")
    }

    private fun disconnectInternal(clearSaved: Boolean) {
        if (clearSaved) prefs.lastDeviceMac = null
        pendingWriteAck?.complete(false)
        pendingWriteAck = null
        cmdChar = null; stateChar = null; lyricsChar = null; notifyChar = null; canvasChar = null
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                log("Link up! Negotiating 512B MTU...")
                negotiatedMtu = 23
                if (!g.requestMtu(512)) {
                    g.discoverServices()
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                pendingWriteAck?.complete(false)
                cmdChar = null; stateChar = null; lyricsChar = null; notifyChar = null; canvasChar = null
                _connStatus.value = BleConnStatus.DISCONNECTED
                log("Disconnected (status=$status). Auto-reconnect armed.")
                try { g.close() } catch (_: Exception) {}
                if (gatt === g) gatt = null
                // Re-arm passive OS auto-reconnect so it wakes up instantly when keychain powers on
                scope.launch {
                    delay(1500)
                    autoReconnectIfSaved()
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            negotiatedMtu = if (status == BluetoothGatt.GATT_SUCCESS && mtu >= 23) mtu else 23
            log("MTU ready: $negotiatedMtu bytes")
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                log("Service discovery failed ($status)")
                return
            }
            val svc = g.getService(KeychainProtocol.SVC_UUID)
            if (svc == null) {
                log("Keychain GATT service not found on device!")
                return
            }
            cmdChar    = svc.getCharacteristic(KeychainProtocol.CMD_UUID)
            stateChar  = svc.getCharacteristic(KeychainProtocol.STATE_UUID)
            lyricsChar = svc.getCharacteristic(KeychainProtocol.LYRICS_UUID)
            notifyChar = svc.getCharacteristic(KeychainProtocol.NOTIFY_UUID)
            canvasChar = svc.getCharacteristic(KeychainProtocol.CANVAS_UUID)

            // Enable State/Telemetry notifications from ESP32
            stateChar?.let { sc ->
                g.setCharacteristicNotification(sc, true)
                val cccd = sc.getDescriptor(KeychainProtocol.CCCD_UUID)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(cccd)
                    }
                }
            }

            _connStatus.value = BleConnStatus.CONNECTED
            val name = g.device?.name ?: prefs.lastDeviceName
            _connectedName.value = name
            prefs.lastDeviceName = name
            log("Connected to $name! Syncing clock, weather & state...")

            scope.launch {
                delay(250) // Let CCCD write complete before requesting greeting
                sendCmd("SYNC")
                delay(100)
                syncTime()
                syncWeather(prefs.weatherCity)
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            pendingWriteAck?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleIncomingState(String(bytes, Charsets.UTF_8))
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleIncomingState(String(value, Charsets.UTF_8))
        }
    }

    private fun startWriteWorker() {
        scope.launch {
            for (op in writeChannel) {
                val g = gatt ?: continue
                val chr = when (op.charUuid) {
                    KeychainProtocol.CMD_UUID -> cmdChar
                    KeychainProtocol.LYRICS_UUID -> lyricsChar
                    KeychainProtocol.NOTIFY_UUID -> notifyChar
                    KeychainProtocol.CANVAS_UUID -> canvasChar
                    else -> null
                } ?: continue

                val ack = CompletableDeferred<Boolean>()
                pendingWriteAck = ack

                val writeType = if (op.withResponse) {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                }

                val ok = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeCharacteristic(chr, op.payload, writeType) ==
                            android.bluetooth.BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        chr.writeType = writeType
                        @Suppress("DEPRECATION")
                        chr.value = op.payload
                        @Suppress("DEPRECATION")
                        g.writeCharacteristic(chr)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Write exception: ${e.message}")
                    false
                }

                if (ok) {
                    withTimeoutOrNull(350) { ack.await() }
                } else {
                    delay(20)
                }
                pendingWriteAck = null
            }
        }
    }

    private fun enqueueWrite(uuid: UUID, payload: ByteArray, withResponse: Boolean = false) {
        if (!isConnected()) return
        writeChannel.trySend(WriteOp(uuid, payload, withResponse))
    }

    // -------------------------------------------------------------------------
    //  High-Level Commands Matching `keychain_ble.ino`
    // -------------------------------------------------------------------------

    fun sendCmd(cmd: String) {
        enqueueWrite(KeychainProtocol.CMD_UUID, cmd.toByteArray(Charsets.UTF_8))
    }

    fun syncTime() {
        val epoch = System.currentTimeMillis() / 1000L
        val tzMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000L
        val h24 = if (prefs.use24Hour) 1 else 0
        sendCmd("TIME,$epoch,$tzMin,$h24")
    }

    fun syncWeather(cityQuery: String) {
        val q = cityQuery.trim().ifBlank { "Bengaluru" }
        prefs.weatherCity = q
        scope.launch {
            try {
                val enc = URLEncoder.encode(q, "UTF-8")
                val geoJson = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1")
                val results = JSONObject(geoJson).optJSONArray("results")
                if (results == null || results.length() == 0) {
                    log("Weather: city '$q' not found")
                    return@launch
                }
                val loc = results.getJSONObject(0)
                val lat = loc.getDouble("latitude")
                val lon = loc.getDouble("longitude")
                val cityName = KeychainProtocol.toOledAscii(loc.optString("name", q), 14)

                val wxJson = httpGet(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code"
                )
                val cur = JSONObject(wxJson).getJSONObject("current")
                val temp = cur.getDouble("temperature_2m")
                val feels = cur.getDouble("apparent_temperature")
                val hum = cur.getInt("relative_humidity_2m")
                val owmCode = KeychainProtocol.wmoToOwm(cur.getInt("weather_code"))

                val cmd = String.format(
                    Locale.US,
                    "WX,%.1f,%.1f,%d,%d|%s",
                    temp, feels, hum, owmCode, cityName
                )
                sendCmd(cmd)
                log("Weather synced: $cityName ${temp.toInt()}°C")
            } catch (e: Exception) {
                log("Weather sync error: ${e.message}")
            }
        }
    }

    /** Stage 1 instant song metadata + exact millisecond playback lock (<25ms). */
    fun pushMediaState(
        playState: Int, // 0=stop, 1=play, 2=pause
        posMs: Long,
        durMs: Long,
        expectLyrics: Boolean,
        title: String,
        artist: String
    ) {
        val t = KeychainProtocol.toOledAscii(title, 80)
        val a = KeychainProtocol.toOledAscii(artist, 50)
        val safeDur = if (durMs < 10_000L) 180_000L else durMs
        val safePos = posMs.coerceAtLeast(0L)
        val cmd = "MEDIA,$playState,$safePos,$safeDur,${if (expectLyrics) 1 else 0}|$t|$a"
        sendCmd(cmd)
    }

    /** Stage 2 chunked LRC upload matching `LyricsCharCB` in `keychain_ble.ino`. */
    fun pushLyricsChunked(lrcText: String, synced: Boolean) {
        val clean = KeychainProtocol.sanitizeLrc(lrcText)
        val raw = clean.toByteArray(Charsets.UTF_8)
        if (raw.isEmpty()) {
            enqueueWrite(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x00))
            return
        }
        val maxChunk = (negotiatedMtu - 6).coerceIn(18, 220)
        var offset = 0
        var first = true
        while (offset < raw.size) {
            val end = (offset + maxChunk).coerceAtMost(raw.size)
            val sliceLen = end - offset
            val isLast = end >= raw.size

            if (first) {
                val pkt = ByteArray(2 + sliceLen)
                pkt[0] = 0x01
                pkt[1] = if (synced) 1 else 0
                System.arraycopy(raw, offset, pkt, 2, sliceLen)
                enqueueWrite(KeychainProtocol.LYRICS_UUID, pkt)
                first = false
                if (isLast) {
                    enqueueWrite(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x03))
                }
            } else {
                val pkt = ByteArray(1 + sliceLen)
                pkt[0] = if (isLast) 0x03 else 0x02
                System.arraycopy(raw, offset, pkt, 1, sliceLen)
                enqueueWrite(KeychainProtocol.LYRICS_UUID, pkt)
            }
            offset = end
        }
    }

    fun clearLyrics() {
        enqueueWrite(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x00))
    }

    fun pushNotification(app: String, title: String, msg: String, sec: Int = 12, pin: Boolean = false) {
        val a = KeychainProtocol.jsonEscape(KeychainProtocol.toOledAscii(app, 16))
        val t = KeychainProtocol.jsonEscape(KeychainProtocol.toOledAscii(title, 34))
        val m = KeychainProtocol.jsonEscape(KeychainProtocol.toOledAscii(msg, 110))
        val json = """{"app":"$a","title":"$t","msg":"$m","sec":$sec,"pin":$pin}"""
        enqueueWrite(KeychainProtocol.NOTIFY_UUID, json.toByteArray(Charsets.UTF_8))
    }

    fun dismissNotification() {
        enqueueWrite(KeychainProtocol.NOTIFY_UUID, "CLEAR".toByteArray(Charsets.UTF_8))
    }

    /** Sends a full 128x64 monochrome bitmap (1024 bytes) in 8x128B packets. */
    fun pushCanvasFrame(raw1024: ByteArray) {
        if (raw1024.size != 1024) return
        for (chunkIdx in 0 until 8) {
            val pkt = ByteArray(129)
            pkt[0] = chunkIdx.toByte()
            System.arraycopy(raw1024, chunkIdx * 128, pkt, 1, 128)
            enqueueWrite(KeychainProtocol.CANVAS_UUID, pkt)
        }
    }

    // -------------------------------------------------------------------------
    //  Incoming State / Telemetry Parser
    // -------------------------------------------------------------------------

    private fun handleIncomingState(line: String) {
        if (line.isBlank()) return
        val p = line.split(",")
        when (p[0]) {
            "N" -> {
                val names = line.drop(2).split("|").filter { it.isNotBlank() }
                _state.update { it.copy(faces = names) }
            }
            "S" -> {
                if (p.size >= 18) {
                    _state.update {
                        it.copy(
                            faceL = p[1].toIntOrNull() ?: it.faceL,
                            faceR = p[2].toIntOrNull() ?: it.faceR,
                            drawMode = p[3] == "1",
                            shuffleOn = p[4] == "1",
                            shuffleMask = p[5].toIntOrNull() ?: it.shuffleMask,
                            invFace = p[6] == "1",
                            invDraw = p[7] == "1",
                            brightness = p[8].toIntOrNull() ?: it.brightness,
                            stayOnMusic = p[9] == "1",
                            lyricOffsetTenths = p[10].toIntOrNull() ?: it.lyricOffsetTenths,
                            modeL = p[11].toIntOrNull() ?: it.modeL,
                            modeR = p[12].toIntOrNull() ?: it.modeR,
                            mirrorRight = p[13] == "1",
                            burnShift = p[14] == "1",
                            nightDim = p[15] == "1",
                            nightNow = p[16] == "1",
                            lyricAnim = p[17].toIntOrNull() ?: it.lyricAnim,
                            deviceName = p.drop(18).joinToString(",")
                        )
                    }
                }
            }
            "P" -> {
                if (p.size >= 3) {
                    _state.update {
                        it.copy(
                            ecoMode = p[1] == "1",
                            idleOffMin = p[2].toIntOrNull() ?: it.idleOffMin
                        )
                    }
                }
            }
            "C" -> {
                val pipeIdx = line.indexOf('|')
                val head = (if (pipeIdx > 0) line.substring(0, pipeIdx) else line).split(",")
                val ct = if (pipeIdx > 0) line.substring(pipeIdx + 1) else _state.value.city
                _state.update {
                    it.copy(
                        use24 = head.getOrNull(2) == "1",
                        city = ct
                    )
                }
            }
            "T" -> {
                if (p.size >= 9) {
                    val rest = p.drop(8).joinToString(",").split("|")
                    _telemetry.value = TelemetryState(
                        playing = p[1] == "1",
                        paused = p[2] == "1",
                        hasLyrics = p[3] == "1",
                        hasSyncedLyrics = p[4] == "1",
                        tempC = p[5].toFloatOrNull() ?: 0f,
                        humidity = p[6].toIntOrNull() ?: -1,
                        weatherCode = p[7].toIntOrNull() ?: 800,
                        title = rest.getOrNull(0) ?: "Idle",
                        artist = rest.getOrNull(1) ?: "",
                        activeLyric = rest.getOrNull(2)?.removePrefix("~ ") ?: ""
                    )
                }
            }
            "K" -> {
                if (p.size >= 7) {
                    _tools.value = ToolTelemetry(
                        swRunning = p[1] == "1",
                        swMs = p[2].toLongOrNull() ?: 0L,
                        tmRunning = p[3] == "1",
                        tmLeftMs = p[4].toLongOrNull() ?: 0L,
                        tmDurMs = p[5].toLongOrNull() ?: 300_000L,
                        ringing = p[6] == "1"
                    )
                }
            }
        }
    }

    internal fun httpGet(urlStr: String, timeoutMs: Int = 7000): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "KeychainStudio-Android/1.0 (sac.builds)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return body
        } finally {
            conn.disconnect()
        }
    }
}
