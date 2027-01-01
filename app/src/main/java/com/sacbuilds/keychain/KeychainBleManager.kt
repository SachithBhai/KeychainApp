package com.sacbuilds.keychain

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.TimeZone
import java.util.UUID

enum class BleStatus {
    DISCONNECTED, SCANNING, CONNECTING, PAIRING, CONNECTED
}

data class ScannedDevice(
    val name: String,
    val address: String,
    val rssi: Int
)

data class KeychainState(
    val deviceName: String = "Keychain BLE",
    val faces: List<String> = KeychainProtocol.DEFAULT_FACES,
    val faceL: Int = 0,
    val faceR: Int = 0,
    val drawMode: Boolean = false,
    val shuffleOn: Boolean = true,
    val shuffleMask: Int = 0x3FFF,
    val invFace: Boolean = false,
    val invDraw: Boolean = false,
    val brightness: Int = 200,
    val stayOnMusic: Boolean = true,
    val lyricOffsetDeci: Int = 0,
    val modeL: Int = 1,
    val modeR: Int = 0,
    val mirrorRight: Boolean = true,
    val burnShift: Boolean = true,
    val nightDim: Boolean = true,
    val isNightDimmed: Boolean = false,
    val lyricAnim: Int = 0,
    val tzMin: Int = 330,
    val use24: Boolean = false,
    val nightFrom: Int = 0,
    val nightTo: Int = 6,
    val scrollSpd: Int = 30,
    val city: String = "BLR",
    val ecoMode: Boolean = false,
    val idleOffMin: Int = 0,
    val musicActive: Boolean = false,
    val musicPaused: Boolean = false,
    val hasLyrics: Boolean = false,
    val hasSyncedLyrics: Boolean = false,
    val tempC: Float = 0f,
    val hum: Int = -1,
    val wcode: Int = 800,
    val songTitle: String = "Nothing Playing",
    val songArtist: String = "Play music on any app for instant lyrics",
    val activeLyric: String = "Waiting for music...",
    val swRun: Boolean = false,
    val swMs: Long = 0L,
    val tmRun: Boolean = false,
    val tmMs: Long = 300000L,
    val tmDurMs: Long = 300000L,
    val tmAlarm: Boolean = false
)

@SuppressLint("MissingPermission")
object KeychainBleManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var appCtx: Context? = null
    private var gatt: BluetoothGatt? = null
    private var cCmd: BluetoothGattCharacteristic? = null
    private var cState: BluetoothGattCharacteristic? = null
    private var cLyrics: BluetoothGattCharacteristic? = null
    private var cNotify: BluetoothGattCharacteristic? = null
    private var cCanvas: BluetoothGattCharacteristic? = null

    private var onConnectedCallback: (() -> Unit)? = null
    private var bondReceiverRegistered = false
    private var pendingDevice: BluetoothDevice? = null
    private var userInitiatedDisconnect = false
    private var retriedStaleBondForMac: String? = null
    private var lastConnectStartMs = 0L
    private var reconnectJob: Job? = null
    private var scanTimeoutJob: Job? = null

    private val _status = MutableStateFlow(BleStatus.DISCONNECTED)
    val status: StateFlow<BleStatus> = _status.asStateFlow()

    private val _connectedName = MutableStateFlow("")
    val connectedName: StateFlow<String> = _connectedName.asStateFlow()

    private val _state = MutableStateFlow(KeychainState())
    val state: StateFlow<KeychainState> = _state.asStateFlow()

    private val _logLine = MutableStateFlow("Ready to connect")
    val logLine: StateFlow<String> = _logLine.asStateFlow()

    private val _scanned = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val scanned: StateFlow<List<ScannedDevice>> = _scanned.asStateFlow()

    // Shared 128x64 monochrome canvas preserved across tab switches
    val canvasPixels = BooleanArray(128 * 64)
    private val _canvasVersion = MutableStateFlow(0)
    val canvasVersion: StateFlow<Int> = _canvasVersion.asStateFlow()

    private data class WriteOp(
        val charUuid: UUID,
        val payload: ByteArray,
        val withResponse: Boolean
    )

    private val writeChannel = Channel<WriteOp>(capacity = 256)
    @Volatile private var writeAck: CompletableDeferred<Boolean>? = null
    private var writerStarted = false

    fun init(context: Context) {
        val ctx = context.applicationContext
        appCtx = ctx
        if (!bondReceiverRegistered) {
            bondReceiverRegistered = true
            val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(bondReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                ctx.registerReceiver(bondReceiver, filter)
            }
        }
        if (!writerStarted) {
            writerStarted = true
            startWriteLoop()
        }
    }

    fun setOnConnectedCallback(cb: () -> Unit) {
        onConnectedCallback = cb
    }

    fun notifyCanvasChanged() {
        _canvasVersion.value = _canvasVersion.value + 1
    }

    fun clearLocalCanvas(pushToBle: Boolean = true) {
        canvasPixels.fill(false)
        notifyCanvasChanged()
        if (pushToBle) sendCmd("CLR", withResponse = true)
    }

    fun pushFullCanvas() {
        val raw = ByteArray(1024)
        for (n in 0 until 8192) {
            if (canvasPixels[n]) raw[n shr 3] = (raw[n shr 3].toInt() or (128 shr (n and 7))).toByte()
        }
        for (chunk in 0 until 8) {
            val pkt = ByteArray(129)
            pkt[0] = chunk.toByte()
            System.arraycopy(raw, chunk * 128, pkt, 1, 128)
            enqueueWrite(KeychainProtocol.CANVAS_UUID, pkt, withResponse = true)
        }
    }

    fun hasBlePermissions(ctx: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun bluetoothAdapter(ctx: Context): BluetoothAdapter? {
        val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return mgr?.adapter
    }

    private fun log(msg: String) {
        _logLine.value = msg
    }

    // -------------------------------------------------------------------------
    //  Scanning
    // -------------------------------------------------------------------------
    private val scanMap = LinkedHashMap<String, ScannedDevice>()
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = result.device ?: return
            val name = result.scanRecord?.deviceName ?: dev.name ?: "Keychain BLE"
            val entry = ScannedDevice(name = name, address = dev.address, rssi = result.rssi)
            synchronized(scanMap) {
                scanMap[dev.address] = entry
                _scanned.value = scanMap.values.sortedByDescending { it.rssi }
            }
        }
    }

    fun startScan(ctx: Context) {
        if (!hasBlePermissions(ctx)) return
        val adapter = bluetoothAdapter(ctx) ?: return
        val scanner = adapter.bluetoothLeScanner ?: return
        stopScan(ctx)
        synchronized(scanMap) {
            scanMap.clear()
            _scanned.value = emptyList()
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(KeychainProtocol.SVC_UUID)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        if (_status.value == BleStatus.DISCONNECTED) _status.value = BleStatus.SCANNING
        log("Scanning for nearby keychains...")
        try {
            scanner.startScan(listOf(filter), settings, scanCallback)
        } catch (e: Exception) {
            log("Scan error: ${e.message}")
            if (_status.value == BleStatus.SCANNING) _status.value = BleStatus.DISCONNECTED
            return
        }
        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(10_000L)
            stopScan(ctx)
        }
    }

    fun stopScan(ctx: Context) {
        scanTimeoutJob?.cancel()
        if (!hasBlePermissions(ctx)) return
        val scanner = bluetoothAdapter(ctx)?.bluetoothLeScanner ?: return
        try {
            scanner.stopScan(scanCallback)
        } catch (_: Exception) {}
        if (_status.value == BleStatus.SCANNING) _status.value = BleStatus.DISCONNECTED
    }

    // -------------------------------------------------------------------------
    //  Connection, Encrypted PIN Bonding & Stale-Bond Recovery
    // -------------------------------------------------------------------------
    fun autoReconnectIfSaved(ctx: Context) {
        if (!hasBlePermissions(ctx)) return
        if (KeychainPrefs.isUserDisconnected(ctx)) return
        if (_status.value != BleStatus.DISCONNECTED) return
        val mac = KeychainPrefs.getSavedMac(ctx) ?: return
        val name = KeychainPrefs.getSavedName(ctx)
        connect(ctx, mac, name)
    }

    fun connect(ctx: Context, address: String, name: String? = null) {
        init(ctx)
        if (!hasBlePermissions(ctx)) return
        stopScan(ctx)
        reconnectJob?.cancel()
        userInitiatedDisconnect = false
        KeychainPrefs.setUserDisconnected(ctx, false)

        val adapter = bluetoothAdapter(ctx) ?: return
        val dev = try { adapter.getRemoteDevice(address) } catch (_: Exception) { return }
        pendingDevice = dev
        lastConnectStartMs = System.currentTimeMillis()
        closeGattInternal()

        val displayName = name?.takeIf { it.isNotBlank() } ?: dev.name ?: "Keychain BLE"
        _connectedName.value = displayName
        KeychainPrefs.saveDevice(ctx, address, displayName)

        if (dev.bondState == BluetoothDevice.BOND_BONDED) {
            _status.value = BleStatus.CONNECTING
            log("Connecting to $displayName...")
            connectGattNow(ctx, dev)
        } else {
            _status.value = BleStatus.PAIRING
            log("Pairing with $displayName (enter 6-digit OLED PIN)...")
            // Initiating GATT connection triggers ESP32 NimBLE startSecurity() -> OLED PIN popup
            connectGattNow(ctx, dev)
        }
    }

    private fun connectGattNow(ctx: Context, dev: BluetoothDevice) {
        gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            dev.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } else {
            dev.connectGatt(ctx, false, gattCallback)
        }
    }

    fun disconnect(userInitiated: Boolean = true) {
        val ctx = appCtx
        userInitiatedDisconnect = userInitiated
        reconnectJob?.cancel()
        if (userInitiated && ctx != null) {
            KeychainPrefs.setUserDisconnected(ctx, true)
        }
        closeGattInternal()
        _status.value = BleStatus.DISCONNECTED
        log(if (userInitiated) "Disconnected" else "Connection lost")
    }

    fun forgetDevice(ctx: Context) {
        val savedMac = KeychainPrefs.getSavedMac(ctx)
        if (_status.value == BleStatus.CONNECTED) {
            sendCmd("UNPAIR", withResponse = true)
        }
        scope.launch {
            delay(180L)
            disconnect(userInitiated = true)
            KeychainPrefs.clearSavedDevice(ctx)
            retriedStaleBondForMac = null
            if (savedMac != null && hasBlePermissions(ctx)) {
                try {
                    val dev = bluetoothAdapter(ctx)?.getRemoteDevice(savedMac)
                    if (dev != null && dev.bondState != BluetoothDevice.BOND_NONE) {
                        removeBondReflect(dev)
                    }
                } catch (_: Exception) {}
            }
            _connectedName.value = ""
            log("Device forgotten")
        }
    }

    private fun removeBondReflect(device: BluetoothDevice): Boolean {
        return try {
            val m = device.javaClass.getMethod("removeBond")
            (m.invoke(device) as? Boolean) ?: true
        } catch (_: Exception) {
            false
        }
    }

    private fun closeGattInternal() {
        writeAck?.complete(false)
        writeAck = null
        cCmd = null; cState = null; cLyrics = null; cNotify = null; cCanvas = null
        try { gatt?.disconnect() } catch (_: Exception) {}
        try { gatt?.close() } catch (_: Exception) {}
        gatt = null
    }

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
            val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val target = pendingDevice ?: return
            if (dev == null || dev.address != target.address) return

            val prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.BOND_NONE)
            val curr = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)

            when (curr) {
                BluetoothDevice.BOND_BONDING -> {
                    _status.value = BleStatus.PAIRING
                    log("Enter the 6-digit PIN shown on your keychain")
                }
                BluetoothDevice.BOND_BONDED -> {
                    retriedStaleBondForMac = null
                    log("Bonded! Setting up encrypted link...")
                    val g = gatt
                    if (g != null) {
                        g.discoverServices()
                    } else {
                        appCtx?.let { connectGattNow(it, dev) }
                    }
                }
                BluetoothDevice.BOND_NONE -> {
                    if (prev == BluetoothDevice.BOND_BONDING) {
                        // Wrong PIN or user cancelled pairing -> stop cleanly without looping!
                        userInitiatedDisconnect = true
                        closeGattInternal()
                        _status.value = BleStatus.DISCONNECTED
                        log("Pairing cancelled or wrong PIN. Tap Connect to try again.")
                    }
                }
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                log("Link up, negotiating MTU...")
                g.requestMtu(512)
            } else {
                val dev = g.device
                val wasQuickAuthDrop = (System.currentTimeMillis() - lastConnectStartMs) < 5000L &&
                    _status.value != BleStatus.CONNECTED &&
                    !userInitiatedDisconnect
                closeGattInternal()
                _status.value = BleStatus.DISCONNECTED

                // Stale bond recovery: if keychain bonds were wiped via D2 while phone kept old bond,
                // clear the stale phone bond ONCE and re-initiate fresh 6-digit PIN pairing.
                val ctx = appCtx
                if (wasQuickAuthDrop && ctx != null && dev != null &&
                    dev.bondState == BluetoothDevice.BOND_BONDED &&
                    retriedStaleBondForMac != dev.address
                ) {
                    retriedStaleBondForMac = dev.address
                    log("Refreshing stale pairing bond...")
                    removeBondReflect(dev)
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch {
                        delay(1200L)
                        if (!userInitiatedDisconnect) connect(ctx, dev.address, _connectedName.value)
                    }
                    return
                }

                if (!userInitiatedDisconnect && ctx != null && !KeychainPrefs.isUserDisconnected(ctx)) {
                    log("Disconnected (code $status), retrying...")
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch {
                        delay(2500L)
                        autoReconnectIfSaved(ctx)
                    }
                } else {
                    log("Disconnected")
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            log("MTU=$mtu, discovering services...")
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                log("Service discovery failed ($status)")
                return
            }
            val svc = g.getService(KeychainProtocol.SVC_UUID)
            if (svc == null) {
                log("Keychain BLE service not found")
                return
            }
            cCmd = svc.getCharacteristic(KeychainProtocol.CMD_UUID)
            cState = svc.getCharacteristic(KeychainProtocol.STATE_UUID)
            cLyrics = svc.getCharacteristic(KeychainProtocol.LYRICS_UUID)
            cNotify = svc.getCharacteristic(KeychainProtocol.NOTIFY_UUID)
            cCanvas = svc.getCharacteristic(KeychainProtocol.CANVAS_UUID)

            val stChar = cState ?: return
            g.setCharacteristicNotification(stChar, true)
            val cccd = stChar.getDescriptor(KeychainProtocol.CCCD_UUID)
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(cccd)
                }
            } else {
                finishHandshake()
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                finishHandshake()
            } else if (status == BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION ||
                status == BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION ||
                status == 137
            ) {
                _status.value = BleStatus.PAIRING
                log("Waiting for 6-digit OLED PIN pairing...")
            } else {
                log("Notify setup failed ($status)")
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            writeAck?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == KeychainProtocol.STATE_UUID) {
                parseStateLine(String(value, Charsets.UTF_8))
            }
        }

        @Deprecated("Legacy API <33 callback")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                characteristic.uuid == KeychainProtocol.STATE_UUID
            ) {
                val bytes = characteristic.value ?: return
                parseStateLine(String(bytes, Charsets.UTF_8))
            }
        }
    }

    private fun finishHandshake() {
        retriedStaleBondForMac = null
        _status.value = BleStatus.CONNECTED
        log("Connected (encrypted)")
        sendCmd("SYNC", withResponse = true)
        sendTimeSync()
        onConnectedCallback?.invoke()
    }

    // -------------------------------------------------------------------------
    //  Serialized BLE Write Queue with 3x Retries
    // -------------------------------------------------------------------------
    private fun charForUuid(uuid: UUID): BluetoothGattCharacteristic? = when (uuid) {
        KeychainProtocol.CMD_UUID -> cCmd
        KeychainProtocol.LYRICS_UUID -> cLyrics
        KeychainProtocol.NOTIFY_UUID -> cNotify
        KeychainProtocol.CANVAS_UUID -> cCanvas
        else -> null
    }

    private fun enqueueWrite(uuid: UUID, bytes: ByteArray, withResponse: Boolean = false) {
        if (_status.value != BleStatus.CONNECTED) return
        writeChannel.trySend(WriteOp(uuid, bytes, withResponse))
    }

    private fun startWriteLoop() {
        scope.launch {
            for (op in writeChannel) {
                if (_status.value != BleStatus.CONNECTED) continue
                var ok = false
                for (attempt in 0 until 3) {
                    val g = gatt ?: break
                    val chr = charForUuid(op.charUuid) ?: break
                    val writeType = if (op.withResponse) {
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    } else {
                        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    }

                    val deferred = CompletableDeferred<Boolean>()
                    writeAck = deferred

                    val initiated = try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            g.writeCharacteristic(chr, op.payload, writeType) == BluetoothStatusCodes.SUCCESS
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

                    if (initiated) {
                        ok = withTimeoutOrNull(1200L) { deferred.await() } ?: false
                    }
                    writeAck = null
                    if (ok) break
                    delay(28L * (attempt + 1))
                }
                delay(if (op.withResponse) 8L else 12L)
            }
        }
    }

    fun sendCmd(cmd: String, withResponse: Boolean = false) {
        enqueueWrite(KeychainProtocol.CMD_UUID, cmd.toByteArray(Charsets.UTF_8), withResponse)
    }

    fun sendTimeSync() {
        val ctx = appCtx
        val epoch = System.currentTimeMillis() / 1000L
        val tzMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
        val use24 = if (ctx != null) (if (DateFormat.is24HourFormat(ctx)) 1 else 0) else -1
        sendCmd("TIME,$epoch,$tzMin,$use24", withResponse = true)
    }

    fun sendNotificationJson(json: String) {
        enqueueWrite(KeychainProtocol.NOTIFY_UUID, json.toByteArray(Charsets.UTF_8), withResponse = true)
    }

    fun clearNotification() {
        enqueueWrite(KeychainProtocol.NOTIFY_UUID, "CLEAR".toByteArray(Charsets.UTF_8), withResponse = true)
    }

    fun clearLyrics() {
        enqueueWrite(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x00), withResponse = true)
    }

    fun sendLyrics(lrcText: String, synced: Boolean) {
        val raw = lrcText.toByteArray(Charsets.UTF_8)
        if (raw.isEmpty()) {
            clearLyrics()
            return
        }
        val maxLen = minOf(raw.size, 11800)
        val chunkSz = 180
        var off = 0
        var first = true
        while (off < maxLen) {
            val end = minOf(off + chunkSz, maxLen)
            val sliceLen = end - off
            val isLast = end >= maxLen
            if (first) {
                val pkt = ByteArray(2 + sliceLen)
                pkt[0] = 0x01
                pkt[1] = if (synced) 1 else 0
                System.arraycopy(raw, off, pkt, 2, sliceLen)
                enqueueWrite(KeychainProtocol.LYRICS_UUID, pkt, withResponse = true)
                first = false
                if (isLast) {
                    enqueueWrite(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x03), withResponse = true)
                }
            } else {
                val pkt = ByteArray(1 + sliceLen)
                pkt[0] = if (isLast) 0x03 else 0x02
                System.arraycopy(raw, off, pkt, 1, sliceLen)
                enqueueWrite(KeychainProtocol.LYRICS_UUID, pkt, withResponse = true)
            }
            off = end
        }
    }

    // -------------------------------------------------------------------------
    //  Parse State Packets from ESP32 Firmware
    // -------------------------------------------------------------------------
    private fun parseStateLine(line: String) {
        if (line.isEmpty()) return
        val cur = _state.value
        val p = line.split(',')
        when (p[0]) {
            "N" -> {
                val list = line.drop(2).split('|').filter { it.isNotBlank() }
                if (list.isNotEmpty()) _state.value = cur.copy(faces = list)
            }
            "S" -> if (p.size >= 19) {
                _state.value = cur.copy(
                    faceL = p[1].toIntOrNull() ?: cur.faceL,
                    faceR = p[2].toIntOrNull() ?: cur.faceR,
                    drawMode = p[3] == "1",
                    shuffleOn = p[4] == "1",
                    shuffleMask = p[5].toIntOrNull() ?: cur.shuffleMask,
                    invFace = p[6] == "1",
                    invDraw = p[7] == "1",
                    brightness = p[8].toIntOrNull() ?: cur.brightness,
                    stayOnMusic = p[9] == "1",
                    lyricOffsetDeci = p[10].toIntOrNull() ?: cur.lyricOffsetDeci,
                    modeL = p[11].toIntOrNull() ?: cur.modeL,
                    modeR = p[12].toIntOrNull() ?: cur.modeR,
                    mirrorRight = p[13] == "1",
                    burnShift = p[14] == "1",
                    nightDim = p[15] == "1",
                    isNightDimmed = p[16] == "1",
                    lyricAnim = p[17].toIntOrNull() ?: cur.lyricAnim,
                    deviceName = p.drop(18).joinToString(",").ifBlank { cur.deviceName }
                )
            }
            "C" -> {
                val pipeIdx = line.indexOf('|')
                val left = if (pipeIdx > 0) line.substring(0, pipeIdx) else line
                val cityStr = if (pipeIdx > 0) line.substring(pipeIdx + 1) else cur.city
                val cp = left.split(',')
                if (cp.size >= 6) {
                    _state.value = cur.copy(
                        tzMin = cp[1].toIntOrNull() ?: cur.tzMin,
                        use24 = cp[2] == "1",
                        nightFrom = cp[3].toIntOrNull() ?: cur.nightFrom,
                        nightTo = cp[4].toIntOrNull() ?: cur.nightTo,
                        scrollSpd = cp[5].toIntOrNull() ?: cur.scrollSpd,
                        city = cityStr.ifBlank { cur.city }
                    )
                }
            }
            "P" -> if (p.size >= 3) {
                _state.value = cur.copy(
                    ecoMode = p[1] == "1",
                    idleOffMin = p[2].toIntOrNull() ?: cur.idleOffMin
                )
            }
            "K" -> if (p.size >= 7) {
                _state.value = cur.copy(
                    swRun = p[1] == "1",
                    swMs = p[2].toLongOrNull() ?: cur.swMs,
                    tmRun = p[3] == "1",
                    tmMs = p[4].toLongOrNull() ?: cur.tmMs,
                    tmDurMs = p[5].toLongOrNull() ?: cur.tmDurMs,
                    tmAlarm = p[6] == "1"
                )
            }
            "T" -> if (p.size >= 9) {
                val tail = p.drop(8).joinToString(",").split('|')
                _state.value = cur.copy(
                    musicActive = p[1] == "1",
                    musicPaused = p[2] == "1",
                    hasLyrics = p[3] == "1",
                    hasSyncedLyrics = p[4] == "1",
                    tempC = p[5].toFloatOrNull() ?: cur.tempC,
                    hum = p[6].toIntOrNull() ?: cur.hum,
                    wcode = p[7].toIntOrNull() ?: cur.wcode,
                    songTitle = tail.getOrNull(0)?.ifBlank { "Nothing Playing" } ?: cur.songTitle,
                    songArtist = tail.getOrNull(1)?.ifBlank { "Play music on any app" } ?: cur.songArtist,
                    activeLyric = tail.getOrNull(2)?.ifBlank { "Waiting for music..." } ?: cur.activeLyric
                )
            }
        }
    }
}
