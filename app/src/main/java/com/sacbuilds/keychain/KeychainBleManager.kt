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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.TimeZone
import kotlin.math.min

enum class BleStatus { DISCONNECTED, SCANNING, CONNECTING, PAIRING, CONNECTED }

data class ScannedKeychain(
    val name: String,
    val address: String,
    val rssi: Int
)

private data class BleWriteOp(
    val charUuid: java.util.UUID,
    val payload: ByteArray,
    val withResponse: Boolean
)

@SuppressLint("MissingPermission")
object KeychainBleManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(BleStatus.DISCONNECTED)
    val status: StateFlow<BleStatus> = _status.asStateFlow()

    private val _connectedName = MutableStateFlow("")
    val connectedName: StateFlow<String> = _connectedName.asStateFlow()

    private val _state = MutableStateFlow(KeychainState())
    val state: StateFlow<KeychainState> = _state.asStateFlow()

    private val _scanned = MutableStateFlow<List<ScannedKeychain>>(emptyList())
    val scanned: StateFlow<List<ScannedKeychain>> = _scanned.asStateFlow()

    private val _logLine = MutableStateFlow("Ready to pair over encrypted BLE")
    val logLine: StateFlow<String> = _logLine.asStateFlow()

    // Persistent 128x64 monochrome drawing canvas (survives tab switches!)
    private val _canvasVersion = MutableStateFlow(0)
    val canvasVersion: StateFlow<Int> = _canvasVersion.asStateFlow()
    val canvasPixels = BooleanArray(128 * 64)

    private var appContext: Context? = null
    private var gatt: BluetoothGatt? = null
    private var targetDevice: BluetoothDevice? = null
    private var cCmd: BluetoothGattCharacteristic? = null
    private var cState: BluetoothGattCharacteristic? = null
    private var cLyr: BluetoothGattCharacteristic? = null
    private var cNtf: BluetoothGattCharacteristic? = null
    private var cCan: BluetoothGattCharacteristic? = null

    @Volatile private var writeAck: CompletableDeferred<Int>? = null
    @Volatile private var linkReady = false
    @Volatile private var bondReceiverRegistered = false

    private val writeChannel = Channel<BleWriteOp>(capacity = 256)
    private var reconnectJob: Job? = null
    private var scanTimeoutJob: Job? = null
    private var onReadyListener: (() -> Unit)? = null

    init {
        startWritePump()
    }

    fun init(ctx: Context, onReady: (() -> Unit)? = null) {
        appContext = ctx.applicationContext
        if (onReady != null) onReadyListener = onReady
        registerBondReceiverIfNeeded(ctx.applicationContext)
    }

    fun hasBlePermissions(ctx: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun log(msg: String) {
        _logLine.value = msg
    }

    private fun getAdapter(ctx: Context): BluetoothAdapter? {
        val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return mgr?.adapter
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
            if (dev == null || dev.address != targetDevice?.address) return
            val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
            when (state) {
                BluetoothDevice.BOND_BONDING -> {
                    _status.value = BleStatus.PAIRING
                    log("Check OLED for 6-digit BLE PAIR PIN")
                }
                BluetoothDevice.BOND_BONDED -> {
                    log("Encrypted BLE bond complete! Enabling sync...")
                    val g = gatt
                    if (g != null && cState != null) {
                        enableStateNotifications(g)
                    } else {
                        g?.discoverServices()
                    }
                }
                BluetoothDevice.BOND_NONE -> {
                    if (_status.value == BleStatus.PAIRING) {
                        log("Pairing cancelled or wrong PIN")
                        disconnect(userInitiated = true)
                    }
                }
            }
        }
    }

    private fun registerBondReceiverIfNeeded(ctx: Context) {
        if (bondReceiverRegistered) return
        try {
            val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(bondReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(bondReceiver, filter)
            }
            bondReceiverRegistered = true
        } catch (_: Exception) {}
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = result.device ?: return
            val name = result.scanRecord?.deviceName ?: dev.name ?: "Keychain BLE"
            val item = ScannedKeychain(name, dev.address, result.rssi)
            val cur = _scanned.value.toMutableList()
            val idx = cur.indexOfFirst { it.address == item.address }
            if (idx >= 0) cur[idx] = item else cur.add(item)
            _scanned.value = cur.sortedByDescending { it.rssi }
        }

        override fun onScanFailed(errorCode: Int) {
            log("BLE scan failed (code $errorCode)")
            if (_status.value == BleStatus.SCANNING) _status.value = BleStatus.DISCONNECTED
        }
    }

    fun startScan(ctx: Context) {
        init(ctx)
        if (!hasBlePermissions(ctx)) {
            log("Grant Bluetooth permissions first")
            return
        }
        val adapter = getAdapter(ctx)
        if (adapter == null || !adapter.isEnabled) {
            log("Turn on Bluetooth to scan")
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: return
        stopScan(ctx)
        _scanned.value = emptyList()
        if (_status.value == BleStatus.DISCONNECTED) _status.value = BleStatus.SCANNING
        log("Scanning for Keychain BLE...")

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(KeychainProtocol.SVC_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(listOf(filter), settings, scanCallback)
            scanTimeoutJob?.cancel()
            scanTimeoutJob = scope.launch {
                delay(12_000)
                stopScan(ctx)
            }
        } catch (e: Exception) {
            log("Scan error: ${e.message}")
        }
    }

    fun stopScan(ctx: Context) {
        scanTimeoutJob?.cancel()
        if (!hasBlePermissions(ctx)) return
        try {
            getAdapter(ctx)?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {}
        if (_status.value == BleStatus.SCANNING) {
            _status.value = if (linkReady) BleStatus.CONNECTED else BleStatus.DISCONNECTED
        }
    }

    fun connect(ctx: Context, address: String, displayName: String? = null) {
        init(ctx)
        if (!hasBlePermissions(ctx)) {
            log("Grant Bluetooth permissions first")
            return
        }
        val adapter = getAdapter(ctx)
        if (adapter == null || !adapter.isEnabled) {
            log("Bluetooth is OFF")
            return
        }
        stopScan(ctx)
        reconnectJob?.cancel()
        closeGattInternal()

        KeychainPrefs.setUserDisconnected(ctx, false)
        val dev = adapter.getRemoteDevice(address)
        targetDevice = dev
        val safeName = displayName ?: dev.name ?: "Keychain"
        _connectedName.value = safeName
        _status.value = BleStatus.CONNECTING
        log("Connecting to $safeName...")

        gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            dev.connectGatt(ctx.applicationContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } else {
            dev.connectGatt(ctx.applicationContext, false, gattCallback)
        }
    }

    fun autoReconnectIfSaved(ctx: Context) {
        init(ctx)
        if (linkReady || _status.value == BleStatus.CONNECTING || _status.value == BleStatus.PAIRING) return
        if (KeychainPrefs.isUserDisconnected(ctx)) return
        if (!hasBlePermissions(ctx)) return
        val mac = KeychainPrefs.getSavedMac(ctx) ?: return
        val name = KeychainPrefs.getSavedName(ctx) ?: "Keychain"
        connect(ctx, mac, name)
    }

    fun disconnect(userInitiated: Boolean = true) {
        val ctx = appContext
        if (ctx != null && userInitiated) {
            KeychainPrefs.setUserDisconnected(ctx, true)
        }
        reconnectJob?.cancel()
        closeGattInternal()
        _status.value = BleStatus.DISCONNECTED
        log(if (userInitiated) "Disconnected (manual)" else "Disconnected")
    }

    fun forgetDevice(ctx: Context) {
        init(ctx)
        val savedMac = targetDevice?.address ?: KeychainPrefs.getSavedMac(ctx)
        scope.launch {
            if (linkReady) {
                sendCmd("UNPAIR", withResponse = true)
                delay(180)
            }
            disconnect(userInitiated = true)
            KeychainPrefs.clearDevice(ctx)
            if (savedMac != null && hasBlePermissions(ctx)) {
                try {
                    val dev = getAdapter(ctx)?.getRemoteDevice(savedMac)
                    dev?.javaClass?.getMethod("removeBond")?.invoke(dev)
                } catch (_: Exception) {}
            }
            _connectedName.value = ""
            log("Device forgotten & bond cleared")
        }
    }

    private fun closeGattInternal() {
        linkReady = false
        writeAck?.complete(-1)
        writeAck = null
        cCmd = null; cState = null; cLyr = null; cNtf = null; cCan = null
        try { gatt?.disconnect() } catch (_: Exception) {}
        try { gatt?.close() } catch (_: Exception) {}
        gatt = null
    }

    private fun scheduleReconnect() {
        val ctx = appContext ?: return
        if (KeychainPrefs.isUserDisconnected(ctx)) return
        val mac = KeychainPrefs.getSavedMac(ctx) ?: return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(2500)
            if (!linkReady && !KeychainPrefs.isUserDisconnected(ctx)) {
                autoReconnectIfSaved(ctx)
            }
        }
    }

    private fun enableStateNotifications(g: BluetoothGatt) {
        val chr = cState ?: return
        g.setCharacteristicNotification(chr, true)
        val desc = chr.getDescriptor(KeychainProtocol.CCCD_UUID) ?: return
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            g.writeDescriptor(desc)
        }
        if (!ok) {
            log("Retrying BLE notify setup...")
            scope.launch {
                delay(350)
                if (gatt == g && !linkReady) enableStateNotifications(g)
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                log("BLE link up, negotiating MTU...")
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                if (!g.requestMtu(512)) {
                    g.discoverServices()
                }
            } else {
                closeGattInternal()
                _status.value = BleStatus.DISCONNECTED
                log("BLE disconnected (status $status)")
                scheduleReconnect()
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                log("Service discovery failed ($status)")
                disconnect(userInitiated = false)
                return
            }
            val svc = g.getService(KeychainProtocol.SVC_UUID)
            if (svc == null) {
                log("Not a Keychain BLE device")
                disconnect(userInitiated = true)
                return
            }
            cCmd   = svc.getCharacteristic(KeychainProtocol.CMD_UUID)
            cState = svc.getCharacteristic(KeychainProtocol.STATE_UUID)
            cLyr   = svc.getCharacteristic(KeychainProtocol.LYRICS_UUID)
            cNtf   = svc.getCharacteristic(KeychainProtocol.NOTIFY_UUID)
            cCan   = svc.getCharacteristic(KeychainProtocol.CANVAS_UUID)

            val dev = g.device
            if (dev.bondState == BluetoothDevice.BOND_NONE) {
                _status.value = BleStatus.PAIRING
                log("Pairing: enter 6-digit PIN shown on OLED")
                dev.createBond()
            } else if (dev.bondState == BluetoothDevice.BOND_BONDING) {
                _status.value = BleStatus.PAIRING
                log("Waiting for 6-digit OLED PIN...")
            } else {
                enableStateNotifications(g)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (descriptor.uuid != KeychainProtocol.CCCD_UUID) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                linkReady = true
                _status.value = BleStatus.CONNECTED
                val dev = g.device
                val ctx = appContext
                val name = dev.name ?: _connectedName.value.ifBlank { "Keychain" }
                _connectedName.value = name
                if (ctx != null) KeychainPrefs.saveDevice(ctx, dev.address, name)
                log("Encrypted BLE connected ($name)")
                // Exact readiness trigger (replaces old fixed 250ms delay!)
                sendCmd("SYNC", withResponse = true)
                sendTimeSync()
                onReadyListener?.invoke()
            } else if (status == BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION ||
                status == BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION) {
                _status.value = BleStatus.PAIRING
                log("Enter 6-digit PIN shown on OLED...")
                g.device.createBond()
            } else {
                log("Notify enable error ($status)")
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            writeAck?.complete(status)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == KeychainProtocol.STATE_UUID) {
                val line = value.toString(Charsets.UTF_8)
                _state.value = KeychainProtocol.parseStateLine(line, _state.value)
            }
        }

        @Suppress("DEPRECATION")
        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                characteristic.uuid == KeychainProtocol.STATE_UUID) {
                val bytes = characteristic.value ?: return
                val line = bytes.toString(Charsets.UTF_8)
                _state.value = KeychainProtocol.parseStateLine(line, _state.value)
            }
        }
    }

    // Serialized write pump with up to 3 automatic retries on BLE hiccups!
    private fun startWritePump() {
        scope.launch {
            for (op in writeChannel) {
                if (!linkReady) continue
                val g = gatt ?: continue
                val chr = when (op.charUuid) {
                    KeychainProtocol.CMD_UUID -> cCmd
                    KeychainProtocol.LYRICS_UUID -> cLyr
                    KeychainProtocol.NOTIFY_UUID -> cNtf
                    KeychainProtocol.CANVAS_UUID -> cCan
                    else -> null
                } ?: continue

                val wType = if (op.withResponse) {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                }

                var sentOk = false
                for (attempt in 1..3) {
                    if (!linkReady || gatt != g) break
                    val ack = CompletableDeferred<Int>()
                    writeAck = ack

                    val started = try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            g.writeCharacteristic(chr, op.payload, wType) == BluetoothStatusCodes.SUCCESS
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

                    if (!started) {
                        writeAck = null
                        delay(attempt * 45L)
                        continue
                    }

                    val st = withTimeoutOrNull(if (op.withResponse) 1200L else 300L) { ack.await() }
                    writeAck = null
                    if (st == BluetoothGatt.GATT_SUCCESS || (!op.withResponse && st == null)) {
                        sentOk = true
                        break
                    }
                    delay(attempt * 50L)
                }

                if (!sentOk && op.withResponse) {
                    log("BLE packet retry exhausted")
                }
                if (!op.withResponse) delay(10)
            }
        }
    }

    private fun enqueue(uuid: java.util.UUID, bytes: ByteArray, withResponse: Boolean) {
        if (!linkReady) return
        writeChannel.trySend(BleWriteOp(uuid, bytes, withResponse))
    }

    fun sendCmd(cmd: String, withResponse: Boolean = false) {
        enqueue(KeychainProtocol.CMD_UUID, cmd.toByteArray(Charsets.UTF_8), withResponse)
    }

    fun sendTimeSync(use24Override: Int = -1) {
        val epochSec = System.currentTimeMillis() / 1000L
        val tzMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        sendCmd("TIME,$epochSec,$tzMin,$use24Override", withResponse = true)
    }

    fun sendMedia(
        playState: Int,
        posMs: Long,
        durMs: Long,
        expectLyrics: Boolean,
        title: String,
        artist: String
    ) {
        val safeTit = KeychainProtocol.toOledAscii(title, "Track").replace("|", "/").take(76)
        val safeArt = KeychainProtocol.toOledAscii(artist, "").replace("|", "/").take(54)
        val safeDur = durMs.coerceAtLeast(15_000L)
        val safePos = posMs.coerceAtLeast(0L)
        val cmd = "MEDIA,$playState,$safePos,$safeDur,${if (expectLyrics) 1 else 0}|$safeTit|$safeArt"
        sendCmd(cmd, withResponse = true)
    }

    fun sendLyrics(lrcText: String, synced: Boolean) {
        val clean = KeychainProtocol.toOledAscii(lrcText, preserveNewlines = true)
        val raw = clean.toByteArray(Charsets.UTF_8)
        if (raw.isEmpty()) {
            clearLyrics()
            return
        }
        val chunkSz = 156
        var off = 0
        var first = true
        while (off < raw.size) {
            val end = min(off + chunkSz, raw.size)
            val slice = raw.copyOfRange(off, end)
            off = end
            val isLast = off >= raw.size
            if (first) {
                val pkt = ByteArray(2 + slice.size)
                pkt[0] = 0x01
                pkt[1] = if (synced) 1 else 0
                System.arraycopy(slice, 0, pkt, 2, slice.size)
                enqueue(KeychainProtocol.LYRICS_UUID, pkt, withResponse = true)
                first = false
                if (isLast) {
                    enqueue(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x03), withResponse = true)
                }
            } else {
                val pkt = ByteArray(1 + slice.size)
                pkt[0] = if (isLast) 0x03 else 0x02
                System.arraycopy(slice, 0, pkt, 1, slice.size)
                enqueue(KeychainProtocol.LYRICS_UUID, pkt, withResponse = true)
            }
        }
    }

    fun clearLyrics() {
        enqueue(KeychainProtocol.LYRICS_UUID, byteArrayOf(0x00), withResponse = true)
    }

    fun sendNotificationJson(json: String) {
        enqueue(KeychainProtocol.NOTIFY_UUID, json.toByteArray(Charsets.UTF_8), withResponse = true)
    }

    fun clearNotification() {
        enqueue(KeychainProtocol.NOTIFY_UUID, "CLEAR".toByteArray(Charsets.UTF_8), withResponse = true)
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
        val packed = ByteArray(1024)
        for (i in 0 until 8192) {
            if (canvasPixels[i]) {
                packed[i shr 3] = (packed[i shr 3].toInt() or (128 shr (i and 7))).toByte()
            }
        }
        for (chunk in 0 until 8) {
            val pkt = ByteArray(129)
            pkt[0] = chunk.toByte()
            System.arraycopy(packed, chunk * 128, pkt, 1, 128)
            enqueue(KeychainProtocol.CANVAS_UUID, pkt, withResponse = true)
        }
    }
}
