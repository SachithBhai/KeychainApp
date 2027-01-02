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
import android.graphics.Bitmap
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

    private val _scanResults = MutableStateFlow<List<ScanEntry>>(emptyList())
    val scanResults: StateFlow<List<ScanEntry>> = _scanResults.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _bleLog = MutableStateFlow("Ready to connect")
    val bleLog: StateFlow<String> = _bleLog.asStateFlow()

    private val _bleError = MutableStateFlow<String?>(null)
    val bleError: StateFlow<String?> = _bleError.asStateFlow()

    // Persistent 128x64 monochrome drawing buffer + multi-step Undo/Redo stacks
    val canvasPixels = BooleanArray(128 * 64)
    private val canvasUndoStack = ArrayDeque<BooleanArray>()
    private val canvasRedoStack = ArrayDeque<BooleanArray>()
    private val _canvasVersion = MutableStateFlow(0)
    val canvasVersion: StateFlow<Int> = _canvasVersion.asStateFlow()
    private val _canUndoCanvas = MutableStateFlow(false)
    val canUndoCanvas: StateFlow<Boolean> = _canUndoCanvas.asStateFlow()
    private val _canRedoCanvas = MutableStateFlow(false)
    val canRedoCanvas: StateFlow<Boolean> = _canRedoCanvas.asStateFlow()

    // Persistent Stopwatch Laps
    private val _stopwatchLaps = MutableStateFlow<List<Long>>(emptyList())
    val stopwatchLaps: StateFlow<List<Long>> = _stopwatchLaps.asStateFlow()

    @Volatile private var lastTmAlarmState = false
    @Volatile private var onConnectedHook: (() -> Unit)? = null
    @Volatile private var staleBondRecoveryAttempted = false
    @Volatile private var waitingForBond = false

    private data class WriteOp(
        val uuid: UUID,
        val payload: ByteArray,
        val reliable: Boolean,
        val retries: Int = 2
    )

    private val writeQueue = Channel<WriteOp>(capacity = 256)
    @Volatile private var writeAck: CompletableDeferred<Int>? = null
    @Volatile private var cccdAck: CompletableDeferred<Boolean>? = null
    private var reconnectJob: Job? = null
    private var scanStopJob: Job? = null
    private var bondReceiverRegistered = false

    private val bondReceiver = object : BroadcastReceiver() {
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
                    log("Enter the 6-digit PIN shown on the keychain OLED")
                }
                BluetoothDevice.BOND_BONDED -> {
                    waitingForBond = false
                    staleBondRecoveryAttempted = false
                    _bleError.value = null
                    log("Encrypted bond complete")
                    gatt?.discoverServices()
                }
                BluetoothDevice.BOND_NONE -> {
                    if (prev == BluetoothDevice.BOND_BONDING) {
                        waitingForBond = false
                        _bleError.value = "Pairing failed or PIN cancelled. Tap Connect to try again."
                        log("Pairing cancelled or wrong PIN")
                        disconnect(forgetDevice = false, markUserDisconnected = true)
                    }
                }
            }
        }
    }

    init {
        startWritePump()
    }

    fun setOnConnectedHook(cb: () -> Unit) {
        onConnectedHook = cb
    }

    fun init(ctx: Context) {
        val app = ctx.applicationContext
        appContext = app
        val bm = app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = bm?.adapter
        if (!bondReceiverRegistered) {
            try {
                val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                if (Build.VERSION.SDK_INT >= 33) {
                    app.registerReceiver(bondReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    app.registerReceiver(bondReceiver, filter)
                }
                bondReceiverRegistered = true
            } catch (_: Exception) {}
        }
    }

    private fun log(msg: String) {
        _bleLog.value = msg
    }

    fun autoReconnectIfSaved() {
        val ctx = appContext ?: return
        if (KeychainPrefs.isUserDisconnected(ctx)) return
        if (_connectionState.value != ConnectionState.DISCONNECTED) return
        val addr = KeychainPrefs.getDeviceAddr(ctx) ?: return
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) return
        try {
            val dev = adapter.getRemoteDevice(addr)
            connect(dev, isAuto = true)
        } catch (_: Exception) {}
    }

    fun startScan() {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) {
            _bleError.value = "Turn on Bluetooth to scan for your keychain."
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: return
        stopScan()
        _bleError.value = null
        _scanResults.value = emptyList()
        _isScanning.value = true
        if (_connectionState.value == ConnectionState.DISCONNECTED) {
            _connectionState.value = ConnectionState.SCANNING
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(KeychainProtocol.SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(listOf(filter), settings, scanCb)
            log("Scanning for keychains...")
        } catch (e: Exception) {
            _isScanning.value = false
            _bleError.value = "Scan error: ${e.message}"
        }

        scanStopJob?.cancel()
        scanStopJob = scope.launch {
            delay(12_000L)
            stopScan()
        }
    }

    fun stopScan() {
        scanStopJob?.cancel()
        if (!_isScanning.value) return
        _isScanning.value = false
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCb)
        } catch (_: Exception) {}
        if (_connectionState.value == ConnectionState.SCANNING) {
            _connectionState.value = ConnectionState.DISCONNECTED
        }
    }

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = result.device ?: return
            val name = result.scanRecord?.deviceName ?: dev.name ?: "Keychain"
            val entry = ScanEntry(name = name, address = dev.address, rssi = result.rssi, device = dev)
            _scanResults.update { list ->
                val filtered = list.filterNot { it.address == entry.address }
                (filtered + entry).sortedByDescending { it.rssi }
            }
        }
    }

    fun connect(device: BluetoothDevice, isAuto: Boolean = false) {
        val ctx = appContext ?: return
        stopScan()
        reconnectJob?.cancel()
        _bleError.value = null
        if (!isAuto) {
            KeychainPrefs.setUserDisconnected(ctx, false)
            staleBondRecoveryAttempted = false
        }
        closeGattInternal()
        activeDevice = device
        waitingForBond = (device.bondState != BluetoothDevice.BOND_BONDED)
        _connectionState.value = ConnectionState.CONNECTING
        log("Connecting to ${device.name ?: "Keychain"}...")
        gatt = device.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect(forgetDevice: Boolean = false, markUserDisconnected: Boolean = true) {
        val ctx = appContext
        reconnectJob?.cancel()
        waitingForBond = false
        if (ctx != null) {
            if (forgetDevice) {
                val dev = activeDevice
                if (_connectionState.value == ConnectionState.CONNECTED) {
                    sendCommand("UNPAIR", reliable = true)
                }
                if (dev != null) removeBondReflective(dev)
                KeychainPrefs.clearDevice(ctx)
            } else if (markUserDisconnected) {
                KeychainPrefs.setUserDisconnected(ctx, true)
            }
        }
        closeGattInternal()
        _connectionState.value = ConnectionState.DISCONNECTED
        log(if (forgetDevice) "Device forgotten" else "Disconnected")
    }

    private fun removeBondReflective(device: BluetoothDevice) {
        try {
            val m = device.javaClass.getMethod("removeBond")
            m.invoke(device)
        } catch (_: Exception) {}
    }

    private fun closeGattInternal() {
        try { gatt?.disconnect() } catch (_: Exception) {}
        try { gatt?.close() } catch (_: Exception) {}
        gatt = null
        cCmd = null; cState = null; cLyrics = null; cNotify = null; cCanvas = null
    }

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                log("Connected — negotiating link...")
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                g.requestMtu(512)
            } else {
                val dev = g.device
                val wasBonded = (dev?.bondState == BluetoothDevice.BOND_BONDED)
                closeGattInternal()
                _connectionState.value = ConnectionState.DISCONNECTED

                // Automatic stale-bond recovery (e.g. if user wiped bonds via D2 boot hold)
                val authFailure = (status == 5 || status == 8 || status == 19 || status == 22 || status == 133 || status == 137)
                if (dev != null && wasBonded && authFailure && !staleBondRecoveryAttempted) {
                    staleBondRecoveryAttempted = true
                    log("Resetting stale Bluetooth bond...")
                    removeBondReflective(dev)
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch {
                        delay(1200L)
                        connect(dev, isAuto = false)
                    }
                    return
                }

                if (waitingForBond) {
                    waitingForBond = false
                    _bleError.value = "Pairing did not complete. Tap Connect and enter the 6-digit OLED PIN."
                    return
                }

                val ctx = appContext
                if (ctx != null && !KeychainPrefs.isUserDisconnected(ctx) && KeychainPrefs.getDeviceAddr(ctx) != null) {
                    log("Link lost (status $status) — reconnecting...")
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch {
                        delay(2500L)
                        autoReconnectIfSaved()
                    }
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            val dev = g.device
            if (dev.bondState == BluetoothDevice.BOND_BONDED) {
                g.discoverServices()
            } else if (dev.bondState == BluetoothDevice.BOND_NONE) {
                _connectionState.value = ConnectionState.PAIRING
                waitingForBond = true
                dev.createBond()
            } else {
                _connectionState.value = ConnectionState.PAIRING
                waitingForBond = true
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _bleError.value = "Could not discover keychain service."
                disconnect(forgetDevice = false, markUserDisconnected = false)
                return
            }
            val svc = g.getService(KeychainProtocol.SERVICE_UUID)
            if (svc == null) {
                _bleError.value = "Keychain BLE service not found."
                disconnect(forgetDevice = false, markUserDisconnected = false)
                return
            }
            cCmd = svc.getCharacteristic(KeychainProtocol.CMD_UUID)
            cState = svc.getCharacteristic(KeychainProtocol.STATE_UUID)
            cLyrics = svc.getCharacteristic(KeychainProtocol.LYRICS_UUID)
            cNotify = svc.getCharacteristic(KeychainProtocol.NOTIFY_UUID)
            cCanvas = svc.getCharacteristic(KeychainProtocol.CANVAS_UUID)

            scope.launch {
                val ok = enableStateNotifications(g)
                if (!ok) {
                    // Handle stale bond where CCCD write fails with insufficient auth
                    val dev = g.device
                    if (dev != null && dev.bondState == BluetoothDevice.BOND_BONDED && !staleBondRecoveryAttempted) {
                        staleBondRecoveryAttempted = true
                        log("Auth mismatch — refreshing bond...")
                        closeGattInternal()
                        removeBondReflective(dev)
                        delay(1200L)
                        connect(dev, isAuto = false)
                        return@launch
                    }
                }
                val ctx = appContext
                val dev = g.device
                if (ctx != null && dev != null) {
                    KeychainPrefs.saveDevice(ctx, dev.address, dev.name ?: "Keychain")
                }
                _connectionState.value = ConnectionState.CONNECTED
                _bleError.value = null
                staleBondRecoveryAttempted = false
                log("Connected & encrypted")
                sendCommand("SYNC", reliable = true)
                syncTimeNow()
                onConnectedHook?.invoke()
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            cccdAck?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            writeAck?.complete(status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            if (characteristic.uuid == KeychainProtocol.STATE_UUID) {
                parseStateLine(String(value, Charsets.UTF_8))
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33 && characteristic.uuid == KeychainProtocol.STATE_UUID) {
                val bytes = characteristic.value ?: return
                parseStateLine(String(bytes, Charsets.UTF_8))
            }
        }
    }

    private suspend fun enableStateNotifications(g: BluetoothGatt): Boolean {
        val chr = cState ?: return false
        g.setCharacteristicNotification(chr, true)
        val cccd = chr.getDescriptor(KeychainProtocol.CCCD_UUID) ?: return true
        val ack = CompletableDeferred<Boolean>()
        cccdAck = ack
        val started = if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            g.writeDescriptor(cccd)
        }
        if (!started) return false
        return withTimeoutOrNull(3000L) { ack.await() } ?: false
    }

    private fun startWritePump() {
        scope.launch {
            for (op in writeQueue) {
                if (_connectionState.value != ConnectionState.CONNECTED && op.uuid != KeychainProtocol.CMD_UUID) continue
                val g = gatt ?: continue
                val chr = when (op.uuid) {
                    KeychainProtocol.CMD_UUID -> cCmd
                    KeychainProtocol.LYRICS_UUID -> cLyrics
                    KeychainProtocol.NOTIFY_UUID -> cNotify
                    KeychainProtocol.CANVAS_UUID -> cCanvas
                    else -> null
                } ?: continue

                var attempt = 0
                val maxAttempts = if (op.reliable) (1 + op.retries) else 1
                while (attempt < maxAttempts) {
                    val ack = CompletableDeferred<Int>()
                    writeAck = ack
                    val wType = if (op.reliable) {
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    } else {
                        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    }
                    val initiated = try {
                        if (Build.VERSION.SDK_INT >= 33) {
                            g.writeCharacteristic(chr, op.payload, wType) == BluetoothGatt.GATT_SUCCESS
                        } else {
                            @Suppress("DEPRECATION")
                            chr.writeType = wType
                            @Suppress("DEPRECATION")
                            chr.value = op.payload
                            @Suppress("DEPRECATION")
                            g.writeCharacteristic(chr)
                        }
                    } catch (_: Exception) {
                        false
                    }

                    if (!initiated) {
                        attempt++
                        delay(30L)
                        continue
                    }

                    val status = withTimeoutOrNull(1800L) { ack.await() }
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        break
                    }
                    attempt++
                    delay(35L)
                }
            }
        }
    }

    private fun parseStateLine(line: String) {
        val parts = line.split(",")
        if (parts.isEmpty()) return
        when (parts[0]) {
            "N" -> {
                val names = line.removePrefix("N,").split("|").filter { it.isNotBlank() }
                if (names.isNotEmpty()) {
                    _keychainState.update { it.copy(faces = names) }
                }
            }
            "S" -> {
                if (parts.size >= 19) {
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
                            lyricOffsetDeci = parts[10].toIntOrNull() ?: s.lyricOffsetDeci,
                            modeL = parts[11].toIntOrNull() ?: s.modeL,
                            modeR = parts[12].toIntOrNull() ?: s.modeR,
                            mirrorR = parts[13] == "1",
                            burnShift = parts[14] == "1",
                            nightDim = parts[15] == "1",
                            nightDimActive = parts[16] == "1",
                            lyricAnim = parts[17].toIntOrNull() ?: s.lyricAnim,
                            deviceName = parts[18].ifBlank { s.deviceName }
                        )
                    }
                }
            }
            "C" -> {
                val pipeIdx = line.indexOf('|')
                val left = if (pipeIdx >= 0) line.substring(0, pipeIdx) else line
                val cityVal = if (pipeIdx >= 0) line.substring(pipeIdx + 1) else ""
                val cp = left.split(",")
                if (cp.size >= 6) {
                    _keychainState.update { s ->
                        s.copy(
                            tzMin = cp[1].toIntOrNull() ?: s.tzMin,
                            use24 = cp[2] == "1",
                            nightFrom = cp[3].toIntOrNull() ?: s.nightFrom,
                            nightTo = cp[4].toIntOrNull() ?: s.nightTo,
                            scrollSpd = cp[5].toIntOrNull() ?: s.scrollSpd,
                            city = cityVal.ifBlank { s.city }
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
                    val newAlarm = parts[6] == "1"
                    _keychainState.update { s ->
                        s.copy(
                            swRun = parts[1] == "1",
                            swMs = parts[2].toLongOrNull() ?: s.swMs,
                            tmRun = parts[3] == "1",
                            tmLeftMs = parts[4].toLongOrNull() ?: s.tmLeftMs,
                            tmDurMs = parts[5].toLongOrNull() ?: s.tmDurMs,
                            tmAlarm = newAlarm
                        )
                    }
                    // Ring on the phone when the keychain countdown timer hits 00:00
                    val ctx = appContext
                    if (newAlarm && !lastTmAlarmState && ctx != null) {
                        PhoneAlarmPlayer.startRinging(ctx, "Countdown timer finished!")
                    } else if (!newAlarm && lastTmAlarmState) {
                        if (PhoneAlarmPlayer.activeReason.value == "Countdown timer finished!") {
                            PhoneAlarmPlayer.stopRinging()
                        }
                    }
                    lastTmAlarmState = newAlarm
                }
            }
            "T" -> {
                if (parts.size >= 9) {
                    val tail = parts.drop(8).joinToString(",").split("|")
                    val playing = parts[1] == "1"
                    val tempParsed = parts[5].toFloatOrNull()
                    val humParsed = parts[6].toIntOrNull() ?: -1
                    _keychainState.update { s ->
                        s.copy(
                            musicPlaying = playing,
                            musicPaused = parts[2] == "1",
                            hasLyrics = parts[3] == "1",
                            hasSyncedLyrics = parts[4] == "1",
                            tempC = if (humParsed >= 0) tempParsed else s.tempC,
                            humidity = if (humParsed >= 0) humParsed else s.humidity,
                            wcode = parts[7].toIntOrNull() ?: s.wcode,
                            trackTitle = tail.getOrNull(0)?.ifBlank { "Nothing Playing" } ?: s.trackTitle,
                            trackArtist = tail.getOrNull(1)?.ifBlank { "" } ?: s.trackArtist,
                            liveLyric = tail.getOrNull(2)?.ifBlank { "Waiting for music..." } ?: s.liveLyric
                        )
                    }
                }
            }
        }
    }

    fun sendCommand(cmd: String, reliable: Boolean = true) {
        if (_connectionState.value != ConnectionState.CONNECTED && cmd != "SYNC" && !cmd.startsWith("TIME,")) return
        writeQueue.trySend(WriteOp(KeychainProtocol.CMD_UUID, cmd.toByteArray(Charsets.UTF_8), reliable))
    }

    fun syncTimeNow() {
        val nowSec = System.currentTimeMillis() / 1000L
        val tzMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        sendCommand("TIME,$nowSec,$tzMin,-1", reliable = true)
    }

    fun pushMedia(state: Int, posMs: Long, durMs: Long, expectLyrics: Boolean, title: String, artist: String) {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        val cleanT = toOledAscii(title).replace("|", "/").take(76)
        val cleanA = toOledAscii(artist).replace("|", "/").take(50)
        val exp = if (expectLyrics) 1 else 0
        sendCommand("MEDIA,$state,$posMs,$durMs,$exp|$cleanT|$cleanA", reliable = true)
    }

    fun clearLyrics() {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x00), reliable = true))
    }

    fun pushLyricsChunked(lrcAscii: String, synced: Boolean) {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        val raw = lrcAscii.toByteArray(Charsets.UTF_8)
        if (raw.isEmpty()) {
            clearLyrics()
            return
        }
        val chunkSize = 180
        var offset = 0
        var first = true
        while (offset < raw.size) {
            val len = minOf(chunkSize, raw.size - offset)
            val isLast = (offset + len) >= raw.size
            if (first) {
                val pkt = ByteArray(2 + len)
                pkt[0] = 0x01
                pkt[1] = if (synced) 1 else 0
                System.arraycopy(raw, offset, pkt, 2, len)
                writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, pkt, reliable = true))
                if (isLast) {
                    writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x03), reliable = true))
                }
                first = false
            } else {
                val pkt = ByteArray(1 + len)
                pkt[0] = if (isLast) 0x03 else 0x02
                System.arraycopy(raw, offset, pkt, 1, len)
                writeQueue.trySend(WriteOp(KeychainProtocol.LYRICS_UUID, pkt, reliable = true))
            }
            offset += len
        }
    }

    fun pushNotification(app: String, title: String, msg: String, sec: Int = 12, pin: Boolean = false) {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        val json = JSONObject().apply {
            put("app", toOledAscii(app, fallbackIfEmpty = "ALERT").take(16))
            put("title", toOledAscii(title, fallbackIfEmpty = "Notification").take(34))
            put("msg", toOledAscii(msg, fallbackIfEmpty = "[Message]").take(118))
            put("sec", sec.coerceIn(3, 120))
            put("pin", pin)
        }.toString()
        writeQueue.trySend(WriteOp(KeychainProtocol.NOTIFY_UUID, json.toByteArray(Charsets.UTF_8), reliable = true))
    }

    fun dismissNotification() {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        writeQueue.trySend(WriteOp(KeychainProtocol.NOTIFY_UUID, "CLEAR".toByteArray(Charsets.UTF_8), reliable = true))
    }

    fun addStopwatchLap(ms: Long) {
        if (ms <= 0L) return
        _stopwatchLaps.update { listOf(ms) + it.take(24) }
    }

    fun clearStopwatchLaps() {
        _stopwatchLaps.value = emptyList()
    }

    // =========================================================================
    //  Persistent Pro Canvas Operations (Multi-Undo/Redo, Fill, Shapes, Dither)
    // =========================================================================
    fun saveCanvasUndoPoint() {
        if (canvasUndoStack.size >= 15) canvasUndoStack.removeFirst()
        canvasUndoStack.addLast(canvasPixels.copyOf())
        canvasRedoStack.clear()
        _canUndoCanvas.value = true
        _canRedoCanvas.value = false
    }

    fun undoCanvas() {
        if (canvasUndoStack.isEmpty()) return
        if (canvasRedoStack.size >= 15) canvasRedoStack.removeFirst()
        canvasRedoStack.addLast(canvasPixels.copyOf())
        val snap = canvasUndoStack.removeLast()
        System.arraycopy(snap, 0, canvasPixels, 0, canvasPixels.size)
        _canUndoCanvas.value = canvasUndoStack.isNotEmpty()
        _canRedoCanvas.value = true
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun redoCanvas() {
        if (canvasRedoStack.isEmpty()) return
        if (canvasUndoStack.size >= 15) canvasUndoStack.removeFirst()
        canvasUndoStack.addLast(canvasPixels.copyOf())
        val snap = canvasRedoStack.removeLast()
        System.arraycopy(snap, 0, canvasPixels, 0, canvasPixels.size)
        _canUndoCanvas.value = true
        _canRedoCanvas.value = canvasRedoStack.isNotEmpty()
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun clearLocalCanvas(saveUndo: Boolean = true) {
        if (saveUndo) saveCanvasUndoPoint()
        canvasPixels.fill(false)
        _canvasVersion.update { it + 1 }
        sendCommand("CLR", reliable = true)
    }

    fun drawDotLocal(cx: Int, cy: Int, size: Int, erase: Boolean, mirrorX: Boolean = false) {
        val r = (size / 2).coerceAtLeast(0)
        val r2 = r * r
        fun stampAt(px: Int, py: Int) {
            for (dy in -r..r) {
                for (dx in -r..r) {
                    if (dx * dx + dy * dy <= r2) {
                        val x = px + dx
                        val y = py + dy
                        if (x in 0..127 && y in 0..63) {
                            canvasPixels[y * 128 + x] = !erase
                        }
                    }
                }
            }
        }
        stampAt(cx, cy)
        if (mirrorX) stampAt(127 - cx, cy)
        _canvasVersion.update { it + 1 }
    }

    fun drawLineLocal(x0: Int, y0: Int, x1: Int, y1: Int, size: Int, erase: Boolean, mirrorX: Boolean = false) {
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
            drawDotLocal(cx, cy, size, erase, mirrorX)
            if (cx == tx && cy == ty) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; cx += sx }
            if (e2 <= dx) { err += dx; cy += sy }
        }
    }

    fun floodFillLocal(startX: Int, startY: Int, erase: Boolean = false) {
        val sx = startX.coerceIn(0, 127)
        val sy = startY.coerceIn(0, 63)
        val target = canvasPixels[sy * 128 + sx]
        val replacement = !erase
        if (target == replacement) return
        saveCanvasUndoPoint()
        val queue = IntArray(128 * 64)
        var head = 0
        var tail = 0
        val startIdx = sy * 128 + sx
        canvasPixels[startIdx] = replacement
        queue[tail++] = startIdx
        while (head < tail) {
            val idx = queue[head++]
            val x = idx and 127
            val y = idx shr 7
            if (x > 0 && canvasPixels[idx - 1] == target) {
                canvasPixels[idx - 1] = replacement; queue[tail++] = idx - 1
            }
            if (x < 127 && canvasPixels[idx + 1] == target) {
                canvasPixels[idx + 1] = replacement; queue[tail++] = idx + 1
            }
            if (y > 0 && canvasPixels[idx - 128] == target) {
                canvasPixels[idx - 128] = replacement; queue[tail++] = idx - 128
            }
            if (y < 63 && canvasPixels[idx + 128] == target) {
                canvasPixels[idx + 128] = replacement; queue[tail++] = idx + 128
            }
        }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun drawRectLocal(x0: Int, y0: Int, x1: Int, y1: Int, size: Int, filled: Boolean, erase: Boolean = false) {
        val lx = minOf(x0, x1).coerceIn(0, 127)
        val rx = maxOf(x0, x1).coerceIn(0, 127)
        val ty = minOf(y0, y1).coerceIn(0, 63)
        val by = maxOf(y0, y1).coerceIn(0, 63)
        saveCanvasUndoPoint()
        if (filled) {
            for (y in ty..by) {
                for (x in lx..rx) canvasPixels[y * 128 + x] = !erase
            }
        } else {
            drawLineLocal(lx, ty, rx, ty, size, erase)
            drawLineLocal(rx, ty, rx, by, size, erase)
            drawLineLocal(rx, by, lx, by, size, erase)
            drawLineLocal(lx, by, lx, ty, size, erase)
        }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun drawCircleLocal(cx: Int, cy: Int, rx: Int, ry: Int, size: Int, filled: Boolean, erase: Boolean = false) {
        val radius = kotlin.math.hypot((rx - cx).toDouble(), (ry - cy).toDouble()).toInt().coerceIn(1, 63)
        saveCanvasUndoPoint()
        if (filled) {
            val r2 = radius * radius
            for (y in (cy - radius).coerceAtLeast(0)..(cy + radius).coerceAtMost(63)) {
                for (x in (cx - radius).coerceAtLeast(0)..(cx + radius).coerceAtMost(127)) {
                    val dx = x - cx; val dy = y - cy
                    if (dx * dx + dy * dy <= r2) canvasPixels[y * 128 + x] = !erase
                }
            }
        } else {
            val steps = (radius * 8).coerceAtLeast(24)
            var px = cx + radius; var py = cy
            for (i in 1..steps) {
                val ang = (2.0 * Math.PI * i) / steps
                val nx = (cx + radius * kotlin.math.cos(ang)).toInt().coerceIn(0, 127)
                val ny = (cy + radius * kotlin.math.sin(ang)).toInt().coerceIn(0, 63)
                drawLineLocal(px, py, nx, ny, size, erase)
                px = nx; py = ny
            }
        }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun flipCanvasHorizontal() {
        saveCanvasUndoPoint()
        for (y in 0 until 64) {
            val row = y * 128
            for (x in 0 until 64) {
                val tmp = canvasPixels[row + x]
                canvasPixels[row + x] = canvasPixels[row + (127 - x)]
                canvasPixels[row + (127 - x)] = tmp
            }
        }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun flipCanvasVertical() {
        saveCanvasUndoPoint()
        for (y in 0 until 32) {
            val top = y * 128
            val bot = (63 - y) * 128
            for (x in 0 until 128) {
                val tmp = canvasPixels[top + x]
                canvasPixels[top + x] = canvasPixels[bot + x]
                canvasPixels[bot + x] = tmp
            }
        }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun invertCanvasPixels() {
        saveCanvasUndoPoint()
        for (i in canvasPixels.indices) canvasPixels[i] = !canvasPixels[i]
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun drawShapeLocal(pts: List<Pair<Int, Int>>, size: Int, filled: Boolean, mirrorX: Boolean) {
        if (pts.size < 3) return
        saveCanvasUndoPoint()
        val edges = pts.indices.map { pts[it] to pts[(it + 1) % pts.size] }
        if (filled) {
            for (y in 0 until 64) {
                val xs = edges.filter { (a, b) -> (a.second > y) != (b.second > y) }
                    .map { (a, b) -> a.first + (y - a.second).toFloat() * (b.first - a.first) / (b.second - a.second) }
                    .sorted()
                xs.chunked(2).filter { it.size == 2 }.forEach { (l, r) ->
                    for (x in kotlin.math.ceil(l).toInt()..kotlin.math.floor(r).toInt()) {
                        if (x in 0..127) {
                            canvasPixels[y * 128 + x] = true
                            if (mirrorX) canvasPixels[y * 128 + 127 - x] = true
                        }
                    }
                }
            }
        }
        edges.forEach { (a, b) -> drawLineLocal(a.first, a.second, b.first, b.second, size, false, mirrorX) }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun applyCanvasStamp(kind: String) {
        saveCanvasUndoPoint()
        when (kind) {
            "Heart" -> {
                for (y in 0 until 64) {
                    for (x in 0 until 128) {
                        val nx = (x - 64) / 18.0
                        val ny = -(y - 34) / 18.0
                        val eq = (nx * nx + ny * ny - 1.0)
                        if (eq * eq * eq - nx * nx * ny * ny * ny <= 0.0) {
                            canvasPixels[y * 128 + x] = true
                        }
                    }
                }
            }
            "Star" -> {
                val cx = 64.0; val cy = 32.0
                val pts = Array(10) { i ->
                    val r = if (i % 2 == 0) 24.0 else 10.0
                    val a = -Math.PI / 2.0 + i * Math.PI / 5.0
                    (cx + r * kotlin.math.cos(a)).toInt() to (cy + r * kotlin.math.sin(a)).toInt()
                }
                for (i in 0 until 10) {
                    val (x0, y0) = pts[i]; val (x1, y1) = pts[(i + 1) % 10]
                    drawLineLocal(x0, y0, x1, y1, 2, erase = false)
                }
            }
            "Bolt" -> {
                drawLineLocal(70, 6, 50, 34, 3, erase = false)
                drawLineLocal(50, 34, 65, 34, 3, erase = false)
                drawLineLocal(65, 34, 56, 58, 3, erase = false)
                drawLineLocal(56, 58, 78, 28, 3, erase = false)
                drawLineLocal(78, 28, 63, 28, 3, erase = false)
                drawLineLocal(63, 28, 70, 6, 3, erase = false)
            }
            "Frame" -> {
                for (x in 2..125) {
                    canvasPixels[2 * 128 + x] = true; canvasPixels[3 * 128 + x] = true
                    canvasPixels[60 * 128 + x] = true; canvasPixels[61 * 128 + x] = true
                }
                for (y in 2..61) {
                    canvasPixels[y * 128 + 2] = true; canvasPixels[y * 128 + 3] = true
                    canvasPixels[y * 128 + 124] = true; canvasPixels[y * 128 + 125] = true
                }
            }
            "Smile" -> {
                drawCircleLocal(64, 32, 64 + 24, 32, 2, filled = false)
                drawDotLocal(54, 24, 5, erase = false)
                drawDotLocal(74, 24, 5, erase = false)
                for (deg in 25..155 step 4) {
                    val rad = Math.toRadians(deg.toDouble())
                    val sx = (64 + 13 * kotlin.math.cos(rad)).toInt()
                    val sy = (34 + 11 * kotlin.math.sin(rad)).toInt()
                    drawDotLocal(sx, sy, 2, erase = false)
                }
            }
        }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun importBitmapDithered(src: Bitmap) {
        saveCanvasUndoPoint()
        val scaled = Bitmap.createScaledBitmap(src, 128, 64, true)
        val luma = FloatArray(128 * 64)
        for (y in 0 until 64) {
            for (x in 0 until 128) {
                val p = scaled.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                luma[y * 128 + x] = 0.299f * r + 0.587f * g + 0.114f * b
            }
        }
        if (scaled !== src) scaled.recycle()

        for (y in 0 until 64) {
            for (x in 0 until 128) {
                val idx = y * 128 + x
                val oldVal = luma[idx]
                val newVal = if (oldVal >= 128f) 255f else 0f
                canvasPixels[idx] = (newVal > 127f)
                val err = oldVal - newVal
                if (x + 1 < 128) luma[idx + 1] += err * (7f / 16f)
                if (y + 1 < 64) {
                    if (x > 0) luma[idx + 127] += err * (3f / 16f)
                    luma[idx + 128] += err * (5f / 16f)
                    if (x + 1 < 128) luma[idx + 129] += err * (1f / 16f)
                }
            }
        }
        _canvasVersion.update { it + 1 }
        pushFullCanvasFrame()
    }

    fun pushFullCanvasFrame() {
        if (_connectionState.value != ConnectionState.CONNECTED) return
        val packed = ByteArray(1024)
        for (n in 0 until 8192) {
            if (canvasPixels[n]) {
                packed[n shr 3] = (packed[n shr 3].toInt() or (128 shr (n and 7))).toByte()
            }
        }
        for (chunk in 0 until 8) {
            val pkt = ByteArray(129)
            pkt[0] = chunk.toByte()
            System.arraycopy(packed, chunk * 128, pkt, 1, 128)
            writeQueue.trySend(WriteOp(KeychainProtocol.CANVAS_UUID, pkt, reliable = true))
        }
    }
}

// Outline points for a shape, fitted inside the dragged box.
// 6=Triangle, 7=Diamond, 8=Star, 9=Heart, 10=Hexagon, 11=Arrow
fun shapeOutline(id: Int, sx: Int, sy: Int, ex: Int, ey: Int): List<Pair<Int, Int>> {
    val unit: List<Pair<Double, Double>> = when (id) {
        6 -> listOf(0.5 to 0.0, 1.0 to 1.0, 0.0 to 1.0)
        7 -> listOf(0.5 to 0.0, 1.0 to 0.5, 0.5 to 1.0, 0.0 to 0.5)
        8 -> listOf(0.5 to 0.0, 0.62 to 0.38, 1.0 to 0.38, 0.69 to 0.62, 0.81 to 1.0,
            0.5 to 0.76, 0.19 to 1.0, 0.31 to 0.62, 0.0 to 0.38, 0.38 to 0.38)
        9 -> listOf(0.5 to 0.25, 0.65 to 0.03, 0.85 to 0.0, 1.0 to 0.2, 0.97 to 0.45, 0.5 to 1.0,
            0.03 to 0.45, 0.0 to 0.2, 0.15 to 0.0, 0.35 to 0.03)
        10 -> listOf(0.25 to 0.0, 0.75 to 0.0, 1.0 to 0.5, 0.75 to 1.0, 0.25 to 1.0, 0.0 to 0.5)
        11 -> listOf(0.0 to 0.3, 0.6 to 0.3, 0.6 to 0.0, 1.0 to 0.5, 0.6 to 1.0, 0.6 to 0.7, 0.0 to 0.7)
        else -> emptyList()
    }
    val left = minOf(sx, ex)
    val top = minOf(sy, ey)
    val w = kotlin.math.abs(ex - sx)
    val h = kotlin.math.abs(ey - sy)
    return unit.map { (u, v) -> (left + (u * w).toInt()) to (top + (v * h).toInt()) }
}
