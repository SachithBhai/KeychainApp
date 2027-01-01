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
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import java.util.TimeZone
import java.util.UUID

@SuppressLint("MissingPermission")
object KeychainBleManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var appContext: Context? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var gatt: BluetoothGatt? = null
    private var activeDevice: BluetoothDevice? = null

    private var cCmd: BluetoothGattCharacteristic? = null
    private var cState: BluetoothGattCharacteristic? = null
    private var cLyrics: BluetoothGattCharacteristic? = null
    private var cNotify: BluetoothGattCharacteristic? = null
    private var cCanvas: BluetoothGattCharacteristic? = null

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _keychainState = MutableStateFlow(KeychainState())
    val keychainState: StateFlow<KeychainState> = _keychainState.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedKeychain>>(emptyList())
    val scannedDevices: StateFlow<List<ScannedKeychain>> = _scannedDevices.asStateFlow()

    private val _lastLog = MutableStateFlow("Ready to pair")
    val lastLog: StateFlow<String> = _lastLog.asStateFlow()

    private val _bleError = MutableStateFlow<String?>(null)
    val bleError: StateFlow<String?> = _bleError.asStateFlow()

    // Persistent 128x64 monochrome drawing buffer (survives tab switches) + Undo snapshot
    val canvasPixels = BooleanArray(128 * 64)
    private var canvasUndoSnapshot: BooleanArray? = null
    private val _canvasVersion = MutableStateFlow(0)
    val canvasVersion: StateFlow<Int> = _canvasVersion.asStateFlow()
    private val _canUndoCanvas = MutableStateFlow(false)
    val canUndoCanvas: StateFlow<Boolean> = _canUndoCanvas.asStateFlow()

    private data class WriteOp(
        val charUuid: UUID,
        val payload: ByteArray,
        val reliable: Boolean
    )

    private val writeQueue = Channel<WriteOp>(capacity = 256)
    @Volatile private var writeAck: CompletableDeferred<Int>? = null
    @Volatile private var workerStarted = false
    @Volatile private var bondReceiverRegistered = false
    @Volatile private var staleBondRecoveryAttempted = false
    @Volatile private var manualDisconnectInFlight = false
    @Volatile private var lastAuthTimestamp = 0L

    private var scanStopJob: Job? = null
    private var reconnectJob: Job? = null
    private var bondTimeoutJob: Job? = null
    private var onReadyCallback: (() -> Unit)? = null

    fun init(ctx: Context) {
        if (appContext == null) {
            appContext = ctx.applicationContext
            val bm = appContext?.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bluetoothAdapter = bm?.adapter
        }
        registerBondReceiver()
        startWriteWorker()
    }

    fun setOnReadyCallback(cb: () -> Unit) {
        onReadyCallback = cb
    }

    private fun log(msg: String) {
        _lastLog.value = msg
    }

    private fun registerBondReceiver() {
        val ctx = appContext ?: return
        if (bondReceiverRegistered) return
        val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                val dev = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                } ?: return
                if (activeDevice?.address != dev.address) return

                val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                val prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.BOND_NONE)

                when (state) {
                    BluetoothDevice.BOND_BONDING -> {
                        _connectionState.value = ConnectionState.PAIRING
                        log("Enter the 6-digit PIN shown on your keychain")
                    }
                    BluetoothDevice.BOND_BONDED -> {
                        bondTimeoutJob?.cancel()
                        staleBondRecoveryAttempted = false
                        lastAuthTimestamp = System.currentTimeMillis()
                        log("Encrypted link paired! Finishing setup...")
                        gatt?.discoverServices()
                    }
                    BluetoothDevice.BOND_NONE -> {
                        bondTimeoutJob?.cancel()
                        if (prev == BluetoothDevice.BOND_BONDING) {
                            // User entered wrong PIN or cancelled pairing: stop cleanly, do NOT loop
                            _bleError.value = "Pairing cancelled or wrong PIN. Tap Connect to try again."
                            log("Pairing failed — stopped cleanly")
                            manualDisconnectInFlight = true
                            closeGatt()
                            _connectionState.value = ConnectionState.DISCONNECTED
                        }
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            ctx.registerReceiver(receiver, filter)
        }
        bondReceiverRegistered = true
    }

    private fun startWriteWorker() {
        if (workerStarted) return
        workerStarted = true
        scope.launch {
            for (op in writeQueue) {
                if (_connectionState.value != ConnectionState.CONNECTED) continue
                val g = gatt ?: continue
                val chr = charForUuid(op.charUuid) ?: continue

                var succeeded = false
                val maxAttempts = if (op.reliable) 3 else 2
                for (attempt in 1..maxAttempts) {
                    if (_connectionState.value != ConnectionState.CONNECTED) break
                    val ack = CompletableDeferred<Int>()
                    writeAck = ack

                    val writeType = if (op.reliable) {
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    } else {
                        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    }

                    val initiated = try {
                        if (Build.VERSION.SDK_INT >= 33) {
                            g.writeCharacteristic(chr, op.payload, writeType) == BluetoothGatt.GATT_SUCCESS
                        } else {
                            @Suppress("DEPRECATION")
                            chr.writeType = writeType
                            @Suppress("DEPRECATION")
                            chr.value = op.payload
                            @Suppress("DEPRECATION")
                            g.writeCharacteristic(chr)
                        }
                    } catch (_: Exception) {
                        false
                    }

                    if (!initiated) {
                        writeAck = null
                        delay(28L * attempt)
                        continue
                    }

                    val status = withTimeoutOrNull(if (op.reliable) 1200L else 220L) { ack.await() }
                    writeAck = null
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        succeeded = true
                        break
                    }
                    if (status == BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION ||
                        status == BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION
                    ) {
                        handleStaleBondIfNeeded()
                        break
                    }
                    delay(30L * attempt)
                }
                if (!succeeded && op.reliable) {
                    log("Packet retry exhausted (will keep syncing)")
                }
            }
        }
    }

    private fun charForUuid(uuid: UUID): BluetoothGattCharacteristic? = when (uuid) {
        KeychainProtocol.CMD_UUID -> cCmd
        KeychainProtocol.LYRICS_UUID -> cLyrics
        KeychainProtocol.NOTIFY_UUID -> cNotify
        KeychainProtocol.CANVAS_UUID -> cCanvas
        else -> null
    }

    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _bleError.value = "Please turn on Bluetooth first."
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: return
        _bleError.value = null
        _scannedDevices.value = emptyList()
        if (_connectionState.value == ConnectionState.DISCONNECTED) {
            _connectionState.value = ConnectionState.SCANNING
        }
        log("Scanning for nearby keychains...")

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(KeychainProtocol.SVC_UUID)).build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.stopScan(scanCallback)
            scanner.startScan(filters, settings, scanCallback)
        } catch (e: Exception) {
            _bleError.value = "Scan failed: ${e.message}"
            _connectionState.value = ConnectionState.DISCONNECTED
            return
        }

        scanStopJob?.cancel()
        scanStopJob = scope.launch {
            delay(10_000L)
            stopScan()
        }
    }

    fun stopScan() {
        scanStopJob?.cancel()
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {}
        if (_connectionState.value == ConnectionState.SCANNING) {
            _connectionState.value = ConnectionState.DISCONNECTED
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = result.device ?: return
            val name = result.scanRecord?.deviceName ?: dev.name ?: "Keychain"
            val item = ScannedKeychain(name = name, address = dev.address, rssi = result.rssi)
            _scannedDevices.update { list ->
                val idx = list.indexOfFirst { it.address == item.address }
                if (idx >= 0) list.toMutableList().also { it[idx] = item }
                else list + item
            }
        }
    }

    fun connect(address: String, displayName: String? = null) {
        val ctx = appContext ?: return
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) {
            _bleError.value = "Bluetooth is turned off."
            return
        }

        stopScan()
        reconnectJob?.cancel()
        _bleError.value = null
        manualDisconnectInFlight = false
        staleBondRecoveryAttempted = false
        KeychainPrefs.setUserDisconnected(ctx, false)

        val dev = try {
            adapter.getRemoteDevice(address)
        } catch (_: Exception) {
            _bleError.value = "Invalid keychain address."
            return
        }

        closeGatt()
        activeDevice = dev
        val name = displayName ?: dev.name ?: KeychainPrefs.getSavedName(ctx)
        KeychainPrefs.saveDevice(ctx, address, name)
        _keychainState.update { it.copy(deviceName = name) }
        _connectionState.value = ConnectionState.CONNECTING
        log("Connecting to $name...")

        gatt = dev.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun autoReconnectIfSaved() {
        val ctx = appContext ?: return
        if (KeychainPrefs.isUserDisconnected(ctx)) return
        if (_connectionState.value != ConnectionState.DISCONNECTED) return
        val addr = KeychainPrefs.getSavedAddress(ctx) ?: return
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) return
        connect(addr, KeychainPrefs.getSavedName(ctx))
    }

    fun disconnect(forget: Boolean = false) {
        val ctx = appContext
        reconnectJob?.cancel()
        bondTimeoutJob?.cancel()
        stopScan()
        manualDisconnectInFlight = true
        if (ctx != null) KeychainPrefs.setUserDisconnected(ctx, true)

        scope.launch {
            if (forget && _connectionState.value == ConnectionState.CONNECTED) {
                sendCommand("UNPAIR", reliable = true)
                delay(140L)
            }
            val devToForget = activeDevice
            closeGatt()
            if (forget) {
                if (devToForget != null) removeBondReflect(devToForget)
                if (ctx != null) KeychainPrefs.clearDevice(ctx)
                activeDevice = null
                log("Device forgotten")
            } else {
                log("Disconnected")
            }
            _connectionState.value = ConnectionState.DISCONNECTED
        }
    }

    private fun removeBondReflect(device: BluetoothDevice) {
        try {
            val m = device.javaClass.getMethod("removeBond")
            m.invoke(device)
        } catch (_: Exception) {}
    }

    private fun handleStaleBondIfNeeded() {
        val dev = activeDevice ?: return
        if (staleBondRecoveryAttempted) {
            _bleError.value = "Keychain bond rejected. Forget it in Android Bluetooth settings and pair again."
            manualDisconnectInFlight = true
            closeGatt()
            _connectionState.value = ConnectionState.DISCONNECTED
            return
        }
        staleBondRecoveryAttempted = true
        log("Stale bond detected — refreshing 6-digit PIN pairing...")
        scope.launch {
            removeBondReflect(dev)
            closeGatt()
            delay(500L)
            val ctx = appContext ?: return@launch
            _connectionState.value = ConnectionState.PAIRING
            gatt = dev.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        }
    }

    private fun closeGatt() {
        try { gatt?.disconnect() } catch (_: Exception) {}
        try { gatt?.close() } catch (_: Exception) {}
        gatt = null
        cCmd = null; cState = null; cLyrics = null; cNotify = null; cCanvas = null
        writeAck?.complete(-1)
        writeAck = null
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                log("Connected — negotiating MTU & security...")
                g.requestMtu(512)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val wasConnected = (_connectionState.value == ConnectionState.CONNECTED)
                val wasPairing = (_connectionState.value == ConnectionState.PAIRING)
                val dev = g.device
                closeGatt()

                if (manualDisconnectInFlight) {
                    manualDisconnectInFlight = false
                    _connectionState.value = ConnectionState.DISCONNECTED
                    return
                }

                // If keychain dropped right after connecting while phone still holds an old bond (e.g. D2 reset)
                if (!wasConnected && !wasPairing && dev.bondState == BluetoothDevice.BOND_BONDED &&
                    (status == 8 || status == 19 || status == 22 || status == 133) && !staleBondRecoveryAttempted
                ) {
                    handleStaleBondIfNeeded()
                    return
                }

                _connectionState.value = ConnectionState.DISCONNECTED
                log("Disconnected")

                val ctx = appContext
                if (ctx != null && !KeychainPrefs.isUserDisconnected(ctx) && !wasPairing) {
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch {
                        delay(2500L)
                        autoReconnectIfSaved()
                    }
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (g.device.bondState == BluetoothDevice.BOND_BONDED) {
                g.discoverServices()
            } else {
                _connectionState.value = ConnectionState.PAIRING
                log("Enter the 6-digit PIN shown on your keychain")
                g.device.createBond()
                bondTimeoutJob?.cancel()
                bondTimeoutJob = scope.launch {
                    delay(45_000L)
                    if (_connectionState.value == ConnectionState.PAIRING) {
                        _bleError.value = "Pairing timed out. Tap Connect to try again."
                        manualDisconnectInFlight = true
                        closeGatt()
                        _connectionState.value = ConnectionState.DISCONNECTED
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                handleStaleBondIfNeeded()
                return
            }
            val svc = g.getService(KeychainProtocol.SVC_UUID)
            if (svc == null) {
                _bleError.value = "Not a Keychain BLE device."
                disconnect(forget = false)
                return
            }
            cCmd = svc.getCharacteristic(KeychainProtocol.CMD_UUID)
            cState = svc.getCharacteristic(KeychainProtocol.STATE_UUID)
            cLyrics = svc.getCharacteristic(KeychainProtocol.LYRICS_UUID)
            cNotify = svc.getCharacteristic(KeychainProtocol.NOTIFY_UUID)
            cCanvas = svc.getCharacteristic(KeychainProtocol.CANVAS_UUID)

            val stChr = cState
            if (stChr != null) {
                g.setCharacteristicNotification(stChr, true)
                val cccd = stChr.getDescriptor(KeychainProtocol.CCCD_UUID)
                if (cccd != null) {
                    val ok = if (Build.VERSION.SDK_INT >= 33) {
                        g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothGatt.GATT_SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(cccd)
                    }
                    if (!ok) {
                        // Fallback if descriptor write couldn't start
                        finalizeConnectedSession()
                    }
                } else {
                    finalizeConnectedSession()
                }
            } else {
                finalizeConnectedSession()
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                finalizeConnectedSession()
            } else if (status == BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION ||
                status == BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION
            ) {
                handleStaleBondIfNeeded()
            } else {
                finalizeConnectedSession()
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, chr: BluetoothGattCharacteristic, status: Int) {
            writeAck?.complete(status)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            chr: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (chr.uuid == KeychainProtocol.STATE_UUID) {
                parseStateMessage(String(value, Charsets.UTF_8))
            }
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, chr: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33 && chr.uuid == KeychainProtocol.STATE_UUID) {
                val bytes = chr.value ?: return
                parseStateMessage(String(bytes, Charsets.UTF_8))
            }
        }
    }

    private fun finalizeConnectedSession() {
        _connectionState.value = ConnectionState.CONNECTED
        _bleError.value = null
        staleBondRecoveryAttempted = false
        log("Connected & encrypted — syncing state")
        sendCommand("SYNC", reliable = true)
        syncTime()
        onReadyCallback?.invoke()
    }

    private fun parseStateMessage(line: String) {
        if (line.isEmpty()) return
        val parts = line.split(",")
        when (parts[0]) {
            "N" -> {
                val names = line.drop(2).split("|").filter { it.isNotBlank() }
                if (names.isNotEmpty()) _keychainState.update { it.copy(faces = names) }
            }
            "S" -> {
                if (parts.size >= 18) {
                    _keychainState.update { s ->
                        s.copy(
                            faceL = parts[1].toIntOrNull() ?: s.faceL,
                            faceR = parts[2].toIntOrNull() ?: s.faceR,
                            drawMode = parts[3] == "1",
                            shuffleOn = parts[4] == "1",
                            shuffleMask = parts[5].toIntOrNull() ?: s.shuffleMask,
                            invFace = parts[6] == "1",
                            invDraw = parts[7] == "1",
                            brightness = parts[8].toIntOrNull() ?: s.brightness,
                            stayOnMusic = parts[9] == "1",
                            lyricOffsetDeciSec = parts[10].toIntOrNull() ?: s.lyricOffsetDeciSec,
                            modeL = parts[11].toIntOrNull() ?: s.modeL,
                            modeR = parts[12].toIntOrNull() ?: s.modeR,
                            mirrorRight = parts[13] == "1",
                            burnShift = parts[14] == "1",
                            nightDim = parts[15] == "1",
                            isNightDimmed = parts[16] == "1",
                            lyricAnim = parts[17].toIntOrNull() ?: s.lyricAnim,
                            deviceName = parts.getOrNull(18)?.takeIf { it.isNotBlank() } ?: s.deviceName
                        )
                    }
                }
            }
            "C" -> {
                val pipeIdx = line.indexOf('|')
                val left = if (pipeIdx >= 0) line.substring(0, pipeIdx) else line
                val cityStr = if (pipeIdx >= 0) line.substring(pipeIdx + 1) else ""
                val cp = left.split(",")
                if (cp.size >= 6) {
                    _keychainState.update { s ->
                        s.copy(
                            tzMin = cp[1].toIntOrNull() ?: s.tzMin,
                            use24 = cp[2] == "1",
                            nightFrom = cp[3].toIntOrNull() ?: s.nightFrom,
                            nightTo = cp[4].toIntOrNull() ?: s.nightTo,
                            scrollSpd = cp[5].toIntOrNull() ?: s.scrollSpd,
                            city = cityStr.ifBlank { s.city }
                        )
                    }
                }
            }
            "P" -> {
                if (parts.size >= 3) {
                    _keychainState.update { s ->
                        s.copy(
                            ecoMode = parts[1] == "1",
                            idleOffMin = parts[2].toIntOrNull() ?: s.idleOffMin
                        )
                    }
                }
            }
            "K" -> {
                if (parts.size >= 7) {
                    _keychainState.update { s ->
                        s.copy(
                            swRun = parts[1] == "1",
                            swMs = parts[2].toLongOrNull() ?: s.swMs,
                            tmRun = parts[3] == "1",
                            tmLeftMs = parts[4].toLongOrNull() ?: s.tmLeftMs,
                            tmDurMs = parts[5].toLongOrNull() ?: s.tmDurMs,
                            tmAlarm = parts[6] == "1"
                        )
                    }
                }
            }
            "T" -> {
                if (parts.size >= 9) {
                    val rest = parts.drop(8).joinToString(",")
                    val tp = rest.split("|")
                    _keychainState.update { s ->
                        s.copy(
                            musicPlaying = parts[1] == "1",
                            musicPaused = parts[2] == "1",
                            hasLyrics = parts[3] == "1",
                            hasSynced = parts[4] == "1",
                            tempC = parts[5].toFloatOrNull() ?: s.tempC,
                            humidity = parts[6].toIntOrNull() ?: s.humidity,
                            weatherCode = parts[7].toIntOrNull() ?: s.weatherCode,
                            trackTitle = tp.getOrNull(0)?.ifBlank { "Nothing Playing" } ?: s.trackTitle,
                            trackArtist = tp.getOrNull(1) ?: s.trackArtist,
                            liveLyric = tp.getOrNull(2)?.removePrefix("~ ") ?: s.liveLyric
                        )
                    }
                }
            }
        }
    }

    // =========================================================================
    //  Public Command & Transfer Helpers
    // =========================================================================
    fun sendCommand(cmd: String, reliable: Boolean = true) {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        writeQueue.trySend(WriteOp(KeychainProtocol.CMD_UUID, cmd.toByteArray(Charsets.UTF_8), reliable))
    }

    fun syncTime() {
        val epoch = System.currentTimeMillis() / 1000L
        val tzMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        sendCommand("TIME,$epoch,$tzMin,-1", reliable = true)
        log("Time synced")
    }

    fun pushWeather(tempC: Float, feelsC: Float, humidity: Int, owmCode: Int, city: String) {
        val cleanCity = KeychainProtocol.toOledAscii(city).take(14).ifBlank { "CITY" }
        val cmd = String.format(
            java.util.Locale.US,
            "WX,%.1f,%.1f,%d,%d|%s",
            tempC, feelsC, humidity, owmCode, cleanCity
        )
        sendCommand(cmd, reliable = true)
        log("Weather synced ($cleanCity ${tempC.toInt()}°C)")
    }

    fun pushMedia(state: Int, posMs: Long, durMs: Long, expectLyrics: Boolean, title: String, artist: String) {
        val t = KeychainProtocol.toOledAscii(title, "Track").replace("|", "/").take(88)
        val a = KeychainProtocol.toOledAscii(artist, "").replace("|", "/").take(58)
        sendCommand("MEDIA,$state,$posMs,$durMs,${if (expectLyrics) 1 else 0}|$t|$a", reliable = true)
    }

    fun clearLyrics() {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x00), true))
    }

    fun pushLyrics(lrcText: String, synced: Boolean) {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        val ascii = KeychainProtocol.toOledAscii(lrcText).take(11_500)
        val raw = ascii.toByteArray(Charsets.UTF_8)
        if (raw.isEmpty()) {
            clearLyrics()
            return
        }
        val chunkSize = 180
        var offset = 0
        var first = true
        while (offset < raw.size) {
            val end = minOf(offset + chunkSize, raw.size)
            val slice = raw.copyOfRange(offset, end)
            offset = end
            val isLast = offset >= raw.size
            if (first) {
                val pkt = ByteArray(2 + slice.size)
                pkt[0] = 0x01
                pkt[1] = if (synced) 1 else 0
                System.arraycopy(slice, 0, pkt, 2, slice.size)
                writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, pkt, true))
                first = false
                if (isLast) {
                    writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x03), true))
                }
            } else {
                val pkt = ByteArray(1 + slice.size)
                pkt[0] = if (isLast) 0x03 else 0x02
                System.arraycopy(slice, 0, pkt, 1, slice.size)
                writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, pkt, true))
            }
        }
    }

    fun pushNotification(app: String, title: String, msg: String, sec: Int = 12, pin: Boolean = false) {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        val json = JSONObject().apply {
            put("app", KeychainProtocol.toOledAscii(app, "ALERT").take(16))
            put("title", KeychainProtocol.toOledAscii(title, "Notification").take(34))
            put("msg", KeychainProtocol.toOledAscii(msg, "[Non-Latin / Emoji]").take(116))
            put("sec", sec.coerceIn(3, 60))
            put("pin", pin)
        }.toString()
        writeQueue.trySend(WriteOp(KeychainProtocol.NOTIFY_UUID, json.toByteArray(Charsets.UTF_8), true))
    }

    fun dismissNotification() {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        writeQueue.trySend(WriteOp(KeychainProtocol.NOTIFY_UUID, "CLEAR".toByteArray(Charsets.UTF_8), true))
    }

    // =========================================================================
    //  Persistent Canvas Operations
    // =========================================================================
    fun saveCanvasUndoPoint() {
        canvasUndoSnapshot = canvasPixels.copyOf()
        _canUndoCanvas.value = true
    }

    fun undoCanvas() {
        val snap = canvasUndoSnapshot ?: return
        System.arraycopy(snap, 0, canvasPixels, 0, canvasPixels.size)
        canvasUndoSnapshot = null
        _canUndoCanvas.value = false
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun clearLocalCanvas(saveUndo: Boolean = true) {
        if (saveUndo) saveCanvasUndoPoint()
        canvasPixels.fill(false)
        _canvasVersion.update { it + 1 }
        sendCommand("CLR", reliable = true)
    }

    fun drawDotLocal(cx: Int, cy: Int, size: Int, erase: Boolean) {
        val r = (size / 2).coerceAtLeast(0)
        val r2 = r * r
        for (dy in -r..r) {
            for (dx in -r..r) {
                if (dx * dx + dy * dy <= r2) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0..127 && y in 0..63) {
                        canvasPixels[y * 128 + x] = !erase
                    }
                }
            }
        }
        _canvasVersion.update { it + 1 }
    }

    fun drawLineLocal(x0: Int, y0: Int, x1: Int, y1: Int, size: Int, erase: Boolean) {
        var cx = x0.coerceIn(0, 127)
        var cy = y0.coerceIn(0, 63)
        val tx = x1.coerceIn(0, 127)
        val ty = y1.coerceIn(0, 63)
        val dx = kotlin.math.abs(tx - cx)
        val sx = if (cx < tx) 1 else -1
        val dy = -kotlin.math.abs(ty - cy)
        val sy = if (cy < ty) 1 else -1
        var err = dx + dy
        while (true) {
            drawDotLocal(cx, cy, size, erase)
            if (cx == tx && cy == ty) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; cx += sx }
            if (e2 <= dx) { err += dx; cy += sy }
        }
    }

    fun pushFullCanvasFrame() {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        val packed = ByteArray(1024)
        for (i in 0 until 8192) {
            if (canvasPixels[i]) {
                packed[i shr 3] = (packed[i shr 3].toInt() or (128 shr (i and 7))).toByte()
            }
        }
        for (chunkIdx in 0 until 8) {
            val pkt = ByteArray(129)
            pkt[0] = chunkIdx.toByte()
            System.arraycopy(packed, chunkIdx * 128, pkt, 1, 128)
            writeQueue.trySend(WriteOp(KeychainProtocol.CANVAS_UUID, pkt, true))
        }
    }
}
