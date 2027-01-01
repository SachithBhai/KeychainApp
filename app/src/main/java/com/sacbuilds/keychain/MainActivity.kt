package com.sacbuilds.keychain

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Disciplined Consumer Palette:
//   - Blue (Accent): primary actions & selections
//   - Red (Destructive): destructive actions only
//   - Green (ConnectedGreen): strictly for "Connected" status indicator
private val BgDark         = Color(0xFF060912)
private val CardBg         = Color(0xFF101727)
private val SurfaceElev    = Color(0xFF182236)
private val CardBorder     = Color(0x22FFFFFF)
private val Accent         = Color(0xFF38BDF8)
private val Destructive    = Color(0xFFEF4444)
private val ConnectedGreen = Color(0xFF22C55E)
private val TextMain       = Color(0xFFF1F5F9)
private val TextMuted      = Color(0xFF94A3B8)

private fun isBatteryUnrestricted(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

private fun openBatterySettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (_: Exception) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", ctx.packageName, null)
                }
            )
        } catch (_: Exception) {}
    }
}

private fun formatDuration(ms: Long, showTenth: Boolean = false): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = if (showTenth) safe / 1000L else (safe + 999L) / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val base = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    return if (showTenth) "$base.${(safe / 100L) % 10L}" else base
}

private fun signalStrengthLabel(rssi: Int): String = when {
    rssi >= -65 -> "Strong signal"
    rssi >= -80 -> "Good signal"
    else -> "Nearby"
}

private fun screenModeLabel(modeId: Int): String = when (modeId) {
    0 -> "Auto cycle"
    1 -> "Face only"
    2 -> "Music & lyrics"
    3 -> "Clock"
    4 -> "Weather"
    5 -> "Pairing screen"
    6 -> "Canvas"
    7 -> "Screen off"
    else -> "Auto cycle"
}

private data class AppEntry(val pkg: String, val label: String)

private fun loadLaunchableApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
    }
    val map = LinkedHashMap<String, String>()
    for (ri in resolved) {
        val pkg = ri.activityInfo?.packageName ?: continue
        if (pkg == ctx.packageName) continue
        if (!map.containsKey(pkg)) {
            val lbl = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            map[pkg] = lbl
        }
    }
    for ((pkg, lbl) in KeychainPrefs.KNOWN_APPS) {
        if (!map.containsKey(pkg)) map[pkg] = lbl
    }
    return map.entries.map { AppEntry(it.key, it.value) }.sortedBy { it.label.lowercase() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KeychainBleManager.init(applicationContext)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    secondary = Accent,
                    error = Destructive,
                    background = BgDark,
                    surface = CardBg,
                    onBackground = TextMain,
                    onSurface = TextMain
                )
            ) {
                KeychainStudioApp()
            }
        }
    }
}

private data class NavTab(val label: String, val icon: ImageVector)

@Composable
fun KeychainStudioApp() {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val bleStatus by KeychainBleManager.status.collectAsState()
    val connectedName by KeychainBleManager.connectedName.collectAsState()
    val kState by KeychainBleManager.state.collectAsState()
    val logLine by KeychainBleManager.logLine.collectAsState()
    val isConnected = bleStatus == BleStatus.CONNECTED

    var currentTab by remember { mutableStateOf(0) }
    var showPairDialog by remember { mutableStateOf(false) }

    var hasBlePerm by remember { mutableStateOf(KeychainBleManager.hasBlePermissions(ctx)) }
    var hasNotifPerm by remember { mutableStateOf(KeychainCompanionService.isListenerEnabled(ctx)) }
    var hasBatteryOk by remember { mutableStateOf(isBatteryUnrestricted(ctx)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasBlePerm = KeychainBleManager.hasBlePermissions(ctx)
                hasNotifPerm = KeychainCompanionService.isListenerEnabled(ctx)
                hasBatteryOk = isBatteryUnrestricted(ctx)
                if (hasBlePerm) {
                    KeychainBleManager.autoReconnectIfSaved(ctx)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasBlePerm = KeychainBleManager.hasBlePermissions(ctx)
        if (hasBlePerm) {
            KeychainBleManager.autoReconnectIfSaved(ctx)
        }
    }

    fun requestAllPermissions() {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list += Manifest.permission.BLUETOOTH_SCAN
            list += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            list += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += Manifest.permission.POST_NOTIFICATIONS
        }
        permLauncher.launch(list.toTypedArray())
    }

    fun openPairSheet() {
        if (!hasBlePerm) requestAllPermissions()
        showPairDialog = true
    }

    LaunchedEffect(currentTab, bleStatus) {
        if (bleStatus == BleStatus.CONNECTED) {
            KeychainBleManager.sendCmd("M,${if (currentTab == 2) 1 else 0}")
        }
    }

    val navTabs = remember {
        listOf(
            NavTab("Home", Icons.Rounded.Home),
            NavTab("Faces", Icons.Rounded.Face),
            NavTab("Canvas", Icons.Rounded.Edit),
            NavTab("Alerts", Icons.Rounded.Notifications),
            NavTab("Config", Icons.Rounded.Settings)
        )
    }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            StudioTopBar(
                status = bleStatus,
                deviceName = connectedName.ifBlank { kState.deviceName },
                onPairClick = { openPairSheet() }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = CardBg,
                tonalElevation = 0.dp
            ) {
                navTabs.forEachIndexed { idx, tab ->
                    NavigationBarItem(
                        selected = currentTab == idx,
                        onClick = { currentTab = idx },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = {
                            Text(
                                tab.label,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Accent,
                            selectedTextColor = Accent,
                            indicatorColor = Accent.copy(alpha = 0.16f),
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(BgDark)
        ) {
            if (!isConnected) {
                DisconnectedBanner(
                    status = bleStatus,
                    onConnectClick = { openPairSheet() }
                )
            }

            if (!hasBlePerm || !hasNotifPerm || !hasBatteryOk) {
                SetupChecklistCard(
                    hasBle = hasBlePerm,
                    hasNotif = hasNotifPerm,
                    hasBatteryOk = hasBatteryOk,
                    onGrantBle = { requestAllPermissions() },
                    onGrantNotif = {
                        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onGrantBattery = { openBatterySettings(ctx) }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (currentTab) {
                    0 -> HomeTab(kState, isConnected, currentTab == 2)
                    1 -> FacesTab(kState, isConnected)
                    2 -> CanvasTab(kState, isConnected)
                    3 -> AlertsTab(isConnected)
                    4 -> ConfigTab(kState, isConnected, hasBatteryOk, bleStatus, logLine)
                }
            }
        }
    }

    if (showPairDialog) {
        PairDeviceDialog(
            status = bleStatus,
            connectedName = connectedName,
            onDismiss = {
                KeychainBleManager.stopScan(ctx)
                showPairDialog = false
            }
        )
    }
}

@Composable
private fun StudioTopBar(
    status: BleStatus,
    deviceName: String,
    onPairClick: () -> Unit
) {
    val isConnected = status == BleStatus.CONNECTED
    val dotColor = when (status) {
        BleStatus.CONNECTED -> ConnectedGreen
        BleStatus.PAIRING, BleStatus.CONNECTING, BleStatus.SCANNING -> Accent
        BleStatus.DISCONNECTED -> TextMuted
    }
    val statusLabel = when (status) {
        BleStatus.CONNECTED -> "Connected"
        BleStatus.PAIRING -> "Enter PIN"
        BleStatus.CONNECTING -> "Connecting"
        BleStatus.SCANNING -> "Scanning"
        BleStatus.DISCONNECTED -> "Connect"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_logo),
                contentDescription = "sac.builds logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Keychain Studio", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    if (isConnected) deviceName else "sac.builds",
                    color = TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (isConnected) ConnectedGreen.copy(alpha = 0.14f) else CardBg)
                .border(
                    1.dp,
                    if (isConnected) ConnectedGreen.copy(alpha = 0.5f) else CardBorder,
                    RoundedCornerShape(999.dp)
                )
                .clickable(onClick = onPairClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(8.dp))
            Text(
                statusLabel,
                color = if (isConnected) ConnectedGreen else TextMain,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DisconnectedBanner(
    status: BleStatus,
    onConnectClick: () -> Unit
) {
    val msg = when (status) {
        BleStatus.CONNECTING -> "Connecting to your keychain..."
        BleStatus.PAIRING -> "Check your keychain screen for the 6-digit PIN"
        BleStatus.SCANNING -> "Looking for nearby keychains..."
        else -> "Connect your keychain to control screens and sync live updates."
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElev)
            .border(1.dp, Accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text("Keychain not connected", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(msg, color = TextMuted, fontSize = 12.sp)
        }
        ActionPill(
            label = if (status == BleStatus.DISCONNECTED) "Connect" else "Status",
            tint = Accent,
            onClick = onConnectClick
        )
    }
}

@Composable
private fun SetupChecklistCard(
    hasBle: Boolean,
    hasNotif: Boolean,
    hasBatteryOk: Boolean,
    onGrantBle: () -> Unit,
    onGrantNotif: () -> Unit,
    onGrantBattery: () -> Unit
) {
    GlassCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text("Finish quick setup", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!hasBle) {
                ActionPill("Allow Bluetooth access", Accent, Modifier.fillMaxWidth(), onClick = onGrantBle)
            }
            if (!hasNotif) {
                ActionPill("Allow music & alert sync", Accent, Modifier.fillMaxWidth(), onClick = onGrantNotif)
            }
            if (!hasBatteryOk) {
                ActionPill("Keep background sync active (Battery)", Accent, Modifier.fillMaxWidth(), onClick = onGrantBattery)
            }
        }
    }
}

// =============================================================================
//  LIVE DUAL-OLED PREVIEW WIDGET
// =============================================================================
@Composable
private fun DualOledPreviewCard(kState: KeychainState, isConnected: Boolean) {
    val canvasVersion by KeychainBleManager.canvasVersion.collectAsState()
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(5000L)
        }
    }

    val faceNameL = kState.faces.getOrElse(kState.faceL) { "Flame" }
    val faceNameR = kState.faces.getOrElse(kState.faceR) { faceNameL }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Keychain preview", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                if (isConnected) "Live" else "Offline",
                color = if (isConnected) ConnectedGreen else TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(10.dp))

        // Hardware-style dual OLED bezel housing
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF04060B))
                .border(1.dp, if (isConnected) Accent.copy(alpha = 0.4f) else CardBorder, RoundedCornerShape(16.dp))
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SingleOledPanel(
                label = "Left \u2022 ${screenModeLabel(kState.modeL)}",
                mode = kState.modeL,
                faceName = faceNameL,
                mirrorFace = false,
                kState = kState,
                isConnected = isConnected,
                nowMs = nowMs,
                canvasVersion = canvasVersion,
                modifier = Modifier.weight(1f)
            )
            SingleOledPanel(
                label = "Right \u2022 ${screenModeLabel(kState.modeR)}",
                mode = kState.modeR,
                faceName = faceNameR,
                mirrorFace = kState.mirrorRight,
                kState = kState,
                isConnected = isConnected,
                nowMs = nowMs,
                canvasVersion = canvasVersion,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SingleOledPanel(
    label: String,
    mode: Int,
    faceName: String,
    mirrorFace: Boolean,
    kState: KeychainState,
    isConnected: Boolean,
    nowMs: Long,
    canvasVersion: Int,
    modifier: Modifier = Modifier
) {
    // Resolve what Auto mode is most likely displaying right now
    val effectiveMode = when {
        kState.drawMode && mode != 7 -> 6
        mode == 0 && kState.musicActive -> 2
        mode == 0 -> 1
        else -> mode
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clip(RoundedCornerShape(10.dp))
                .background(if (effectiveMode == 1 && kState.invFace) Color.White else Color.Black)
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                .alpha(if (isConnected) 1f else 0.45f),
            contentAlignment = Alignment.Center
        ) {
            when (effectiveMode) {
                7 -> {
                    Text("Off", color = TextMuted, fontSize = 12.sp)
                }
                1 -> {
                    FaceOledArtwork(
                        faceName = faceName,
                        inverted = kState.invFace,
                        mirrorHoriz = mirrorFace,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                2 -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            if (kState.musicActive) kState.songTitle else "Music idle",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (kState.musicActive) kState.activeLyric else "Play a song",
                            color = Color(0xFFD6EFFF),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                3 -> {
                    val fmt = if (kState.use24) "HH:mm" else "h:mm a"
                    val timeStr = remember(nowMs, kState.use24) {
                        SimpleDateFormat(fmt, Locale.getDefault()).format(Date(nowMs))
                    }
                    Text(timeStr, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                4 -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (kState.hum >= 0) "${kState.tempC.roundToInt()}\u00B0C" else "--\u00B0C",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            kState.city.take(10),
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
                5 -> {
                    Text(
                        if (isConnected) "Paired" else "Scan QR",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
                6 -> {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val _v = canvasVersion
                        val bg = if (kState.invDraw) Color.White else Color.Black
                        val fg = if (kState.invDraw) Color.Black else Color.White
                        drawRect(bg)
                        val pw = size.width / 128f
                        val ph = size.height / 64f
                        for (y in 0 until 64) {
                            val rowOff = y * 128
                            for (x in 0 until 128) {
                                if (KeychainBleManager.canvasPixels[rowOff + x]) {
                                    drawRect(
                                        color = fg,
                                        topLeft = Offset(x * pw, y * ph),
                                        size = Size(pw + 0.5f, ph + 0.5f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// =============================================================================
//  MONOCHROME OLED VECTOR FACE THUMBNAILS (Replaces Emoji!)
// =============================================================================
@Composable
private fun FaceOledArtwork(
    faceName: String,
    inverted: Boolean = false,
    mirrorHoriz: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = if (inverted) Color.White else Color.Black
    val fg = if (inverted) Color.Black else Color.White
    Canvas(
        modifier = modifier.graphicsLayer {
            scaleX = if (mirrorHoriz) -1f else 1f
        }
    ) {
        drawRect(bg)
        val w = size.width
        val h = size.height
        val strokeW = (h * 0.075f).coerceAtLeast(2f)

        when (faceName.lowercase()) {
            "flame" -> {
                listOf(0.32f, 0.68f).forEach { cxFrac ->
                    val cx = w * cxFrac
                    val p = Path().apply {
                        moveTo(cx, h * 0.16f)
                        cubicTo(cx + w * 0.13f, h * 0.36f, cx + w * 0.12f, h * 0.80f, cx, h * 0.84f)
                        cubicTo(cx - w * 0.12f, h * 0.80f, cx - w * 0.13f, h * 0.36f, cx, h * 0.16f)
                        close()
                    }
                    drawPath(p, color = fg)
                    drawOval(bg, Offset(cx - w * 0.045f, h * 0.48f), Size(w * 0.09f, h * 0.28f))
                }
            }
            "angry" -> {
                drawOval(fg, Offset(w * 0.16f, h * 0.34f), Size(w * 0.26f, h * 0.42f))
                drawOval(fg, Offset(w * 0.58f, h * 0.34f), Size(w * 0.26f, h * 0.42f))
                val cut = Path().apply {
                    moveTo(w * 0.10f, h * 0.20f)
                    lineTo(w * 0.50f, h * 0.46f)
                    lineTo(w * 0.90f, h * 0.20f)
                    lineTo(w * 0.90f, h * 0.05f)
                    lineTo(w * 0.10f, h * 0.05f)
                    close()
                }
                drawPath(cut, bg)
            }
            "smile" -> {
                listOf(0.18f, 0.56f).forEach { xFrac ->
                    drawArc(
                        color = fg,
                        startAngle = 195f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(w * xFrac, h * 0.30f),
                        size = Size(w * 0.26f, h * 0.44f),
                        style = Stroke(width = strokeW * 1.4f, cap = StrokeCap.Round)
                    )
                }
            }
            "gengar" -> {
                val leftEye = Path().apply {
                    moveTo(w * 0.14f, h * 0.22f)
                    lineTo(w * 0.45f, h * 0.42f)
                    lineTo(w * 0.20f, h * 0.50f)
                    close()
                }
                val rightEye = Path().apply {
                    moveTo(w * 0.86f, h * 0.22f)
                    lineTo(w * 0.55f, h * 0.42f)
                    lineTo(w * 0.80f, h * 0.50f)
                    close()
                }
                drawPath(leftEye, fg)
                drawPath(rightEye, fg)
                drawArc(
                    color = fg,
                    startAngle = 12f,
                    sweepAngle = 156f,
                    useCenter = false,
                    topLeft = Offset(w * 0.20f, h * 0.48f),
                    size = Size(w * 0.60f, h * 0.38f),
                    style = Stroke(width = strokeW * 1.2f, cap = StrokeCap.Round)
                )
            }
            "headlights" -> {
                drawRoundRect(fg, Offset(w * 0.10f, h * 0.32f), Size(w * 0.28f, h * 0.34f), CornerRadius(h * 0.12f))
                drawRoundRect(fg, Offset(w * 0.62f, h * 0.32f), Size(w * 0.28f, h * 0.34f), CornerRadius(h * 0.12f))
                drawCircle(bg, h * 0.08f, Offset(w * 0.24f, h * 0.49f))
                drawCircle(bg, h * 0.08f, Offset(w * 0.76f, h * 0.49f))
                for (i in 0..2) {
                    val y = h * (0.38f + i * 0.11f)
                    drawLine(fg, Offset(w * 0.43f, y), Offset(w * 0.57f, y), strokeW * 0.7f)
                }
            }
            "kiss" -> {
                drawArc(
                    color = fg, startAngle = 195f, sweepAngle = 150f, useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.32f), size = Size(w * 0.26f, h * 0.38f),
                    style = Stroke(strokeW * 1.3f, cap = StrokeCap.Round)
                )
                drawHeart(Offset(w * 0.70f, h * 0.50f), h * 0.24f, fg)
            }
            "lighteyes" -> {
                listOf(0.30f, 0.70f).forEach { cxFrac ->
                    val cx = w * cxFrac
                    val cy = h * 0.50f
                    drawOval(fg, Offset(cx - w * 0.13f, cy - h * 0.28f), Size(w * 0.26f, h * 0.56f))
                    drawCircle(bg, h * 0.10f, Offset(cx - w * 0.04f, cy - h * 0.09f))
                }
            }
            "sleepy" -> {
                listOf(0.16f, 0.56f).forEach { xFrac ->
                    drawArc(
                        color = fg, startAngle = 0f, sweepAngle = 180f, useCenter = false,
                        topLeft = Offset(w * xFrac, h * 0.34f), size = Size(w * 0.28f, h * 0.32f),
                        style = Stroke(strokeW * 1.3f, cap = StrokeCap.Round)
                    )
                    drawLine(fg, Offset(w * xFrac, h * 0.50f), Offset(w * (xFrac + 0.28f), h * 0.50f), strokeW)
                }
            }
            "smirkcry" -> {
                drawOval(fg, Offset(w * 0.18f, h * 0.26f), Size(w * 0.22f, h * 0.36f))
                drawOval(fg, Offset(w * 0.60f, h * 0.26f), Size(w * 0.22f, h * 0.36f))
                drawCircle(fg, h * 0.07f, Offset(w * 0.76f, h * 0.76f))
                drawLine(fg, Offset(w * 0.38f, h * 0.76f), Offset(w * 0.58f, h * 0.70f), strokeW)
            }
            "sneezing" -> {
                drawLine(fg, Offset(w * 0.18f, h * 0.30f), Offset(w * 0.40f, h * 0.50f), strokeW * 1.3f, StrokeCap.Round)
                drawLine(fg, Offset(w * 0.40f, h * 0.50f), Offset(w * 0.18f, h * 0.70f), strokeW * 1.3f, StrokeCap.Round)
                drawLine(fg, Offset(w * 0.82f, h * 0.30f), Offset(w * 0.60f, h * 0.50f), strokeW * 1.3f, StrokeCap.Round)
                drawLine(fg, Offset(w * 0.60f, h * 0.50f), Offset(w * 0.82f, h * 0.70f), strokeW * 1.3f, StrokeCap.Round)
            }
            "wheel" -> {
                val c = Offset(w * 0.5f, h * 0.5f)
                val r = h * 0.35f
                drawCircle(fg, r, c, style = Stroke(strokeW * 1.2f))
                drawCircle(fg, r * 0.25f, c)
                for (i in 0 until 6) {
                    val a = i * (PI / 3.0)
                    drawLine(fg, c, Offset(c.x + (cos(a) * r).toFloat(), c.y + (sin(a) * r).toFloat()), strokeW * 0.85f)
                }
            }
            "glitch_eye" -> {
                drawOval(fg, Offset(w * 0.22f, h * 0.22f), Size(w * 0.56f, h * 0.56f), style = Stroke(strokeW))
                drawCircle(fg, h * 0.15f, Offset(w * 0.50f, h * 0.50f))
                drawRect(bg, Offset(w * 0.10f, h * 0.44f), Size(w * 0.80f, h * 0.08f))
                drawRect(fg, Offset(w * 0.30f, h * 0.44f), Size(w * 0.46f, h * 0.07f))
            }
            "love" -> {
                drawHeart(Offset(w * 0.30f, h * 0.50f), h * 0.26f, fg)
                drawHeart(Offset(w * 0.70f, h * 0.50f), h * 0.26f, fg)
            }
            "meteor" -> {
                drawLine(fg, Offset(w * 0.16f, h * 0.70f), Offset(w * 0.48f, h * 0.22f), strokeW * 1.1f, StrokeCap.Round)
                drawLine(fg, Offset(w * 0.46f, h * 0.80f), Offset(w * 0.84f, h * 0.26f), strokeW * 1.3f, StrokeCap.Round)
                drawCircle(fg, h * 0.045f, Offset(w * 0.20f, h * 0.25f))
                drawCircle(fg, h * 0.04f, Offset(w * 0.78f, h * 0.72f))
                drawCircle(fg, h * 0.035f, Offset(w * 0.56f, h * 0.20f))
            }
            else -> {
                drawRoundRect(fg, Offset(w * 0.20f, h * 0.28f), Size(w * 0.22f, h * 0.44f), CornerRadius(h * 0.12f))
                drawRoundRect(fg, Offset(w * 0.58f, h * 0.28f), Size(w * 0.22f, h * 0.44f), CornerRadius(h * 0.12f))
            }
        }
    }
}

private fun DrawScope.drawHeart(center: Offset, radius: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y + radius * 0.95f)
        cubicTo(
            center.x - radius * 1.4f, center.y + radius * 0.1f,
            center.x - radius * 1.1f, center.y - radius * 1.1f,
            center.x, center.y - radius * 0.3f
        )
        cubicTo(
            center.x + radius * 1.1f, center.y - radius * 1.1f,
            center.x + radius * 1.4f, center.y + radius * 0.1f,
            center.x, center.y + radius * 0.95f
        )
        close()
    }
    drawPath(p, color = color)
}

// =============================================================================
//  TAB 0: HOME (Dual-OLED Preview + Now Playing & Lyrics + Quick Actions ONLY)
// =============================================================================
@Composable
private fun HomeTab(kState: KeychainState, isConnected: Boolean, isCanvasOpen: Boolean) {
    val ctx = LocalContext.current
    var lyricMode by remember { mutableStateOf(KeychainPrefs.getLyricLangMode(ctx)) }
    val animLabels = listOf("Slide", "Type", "Wave")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DualOledPreviewCard(kState = kState, isConnected = isConnected)

        // Now Playing & Lyrics
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Now playing", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                val badge = when {
                    !isConnected -> "Offline"
                    !kState.musicActive -> "Idle"
                    kState.musicPaused -> "Paused"
                    kState.hasSyncedLyrics -> "Synced lyrics"
                    kState.hasLyrics -> "Lyrics"
                    else -> "Playing"
                }
                Text(
                    badge,
                    color = if (isConnected && kState.musicActive) Accent else TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                kState.songTitle,
                color = TextMain,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                kState.songArtist,
                color = TextMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Monospace reserved strictly for the live lyrics box
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF050811))
                    .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    kState.activeLyric,
                    color = Accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(14.dp))
            val offsetSec = kState.lyricOffsetDeci / 10.0
            val timingLabel = when {
                kState.lyricOffsetDeci == 0 -> "On time"
                kState.lyricOffsetDeci > 0 -> "+${"%.1f".format(offsetSec)}s early"
                else -> "${"%.1f".format(offsetSec)}s late"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lyrics early / late", color = TextMuted, fontSize = 13.sp)
                Text(timingLabel, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn("-0.5s", Modifier.weight(1f), enabled = isConnected) {
                    KeychainBleManager.sendCmd("LO,-500")
                }
                SmallBtn("Reset", Modifier.weight(1f), enabled = isConnected && kState.lyricOffsetDeci != 0) {
                    KeychainBleManager.sendCmd("LO,0")
                }
                SmallBtn("+0.5s", Modifier.weight(1f), enabled = isConnected) {
                    KeychainBleManager.sendCmd("LO,500")
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("Lyric animation", color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                animLabels.forEachIndexed { idx, label ->
                    SelectPill(
                        label = label,
                        selected = kState.lyricAnim == idx,
                        enabled = isConnected,
                        modifier = Modifier.weight(1f),
                        onClick = { KeychainBleManager.sendCmd("LA,$idx") }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("Hindi lyrics", color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                LyricLangMode.values().forEach { mode ->
                    SelectPill(
                        label = mode.label,
                        selected = lyricMode == mode,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            lyricMode = mode
                            KeychainPrefs.setLyricLangMode(ctx, mode)
                            KeychainCompanionService.repushCurrentTrackLyrics()
                        }
                    )
                }
            }
        }

        // Quick Actions
        GlassCard {
            Text("Quick actions", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            ActionPill(
                label = "Sync time & weather",
                tint = Accent,
                enabled = isConnected,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    KeychainBleManager.sendTimeSync()
                    KeychainCompanionService.triggerWeatherSync()
                }
            )
            Spacer(Modifier.height(12.dp))
            Text("Preview on screen (5 seconds)", color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn("Clock", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("PK,1") }
                SmallBtn("Weather", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("PK,2") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn("Lyrics", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("PK,3") }
                SmallBtn("Charging", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("PK,5") }
            }
        }
    }
}

// =============================================================================
//  TAB 1: FACES (Monochrome OLED Thumbnails)
// =============================================================================
@Composable
private fun FacesTab(kState: KeychainState, isConnected: Boolean) {
    var target by remember { mutableStateOf("both") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard {
            Text("Apply face to", color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SelectPill("Both", target == "both", isConnected, Modifier.weight(1f)) { target = "both" }
                SelectPill("Left", target == "left", isConnected, Modifier.weight(1f)) { target = "left" }
                SelectPill("Right", target == "right", isConnected, Modifier.weight(1f)) { target = "right" }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SelectPill(
                    label = if (kState.shuffleOn) "Shuffle: On" else "Shuffle: Off",
                    selected = kState.shuffleOn,
                    enabled = isConnected,
                    modifier = Modifier.weight(1f)
                ) {
                    KeychainBleManager.sendCmd("H,${if (kState.shuffleOn) 0 else 1}")
                }
                SelectPill(
                    label = if (kState.invFace) "Invert: On" else "Invert: Off",
                    selected = kState.invFace,
                    enabled = isConnected,
                    modifier = Modifier.weight(1f)
                ) {
                    KeychainBleManager.sendCmd("IF,${if (kState.invFace) 0 else 1}")
                }
            }
        }

        val rows = kState.faces.withIndex().chunked(2)
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (idx, name) ->
                    val active = when (target) {
                        "left" -> idx == kState.faceL
                        "right" -> idx == kState.faceR
                        else -> idx == kState.faceL && idx == kState.faceR
                    }
                    val displayName = name.replace("_", " ")
                    val tag = when {
                        idx == kState.faceL && idx == kState.faceR -> "Both"
                        idx == kState.faceL -> "Left"
                        idx == kState.faceR -> "Right"
                        else -> ""
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active && isConnected) Accent.copy(alpha = 0.14f) else CardBg)
                            .border(
                                width = if (active && isConnected) 1.5.dp else 1.dp,
                                color = if (active && isConnected) Accent else CardBorder,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .alpha(if (isConnected) 1f else 0.45f)
                            .clickable(enabled = isConnected) {
                                if (kState.shuffleOn) KeychainBleManager.sendCmd("H,0")
                                val cmd = when (target) {
                                    "left" -> "FL,$idx"
                                    "right" -> "FR,$idx"
                                    else -> "FB,$idx"
                                }
                                KeychainBleManager.sendCmd(cmd, withResponse = true)
                            }
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        FaceOledArtwork(
                            faceName = name,
                            inverted = kState.invFace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                displayName,
                                color = TextMain,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (tag.isNotEmpty()) {
                                Text(tag, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// =============================================================================
//  TAB 2: CANVAS (With Undo on Clear + Disabled State When Offline)
// =============================================================================
@Composable
private fun CanvasTab(kState: KeychainState, isConnected: Boolean) {
    val canvasVersion by KeychainBleManager.canvasVersion.collectAsState()
    var erasing by remember { mutableStateOf(false) }
    var penSize by remember { mutableStateOf(2f) }
    var stampText by remember { mutableStateOf("") }
    var clearBeforeStamp by remember { mutableStateOf(true) }
    var undoBackup by remember { mutableStateOf<BooleanArray?>(null) }

    var lastPt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastSendMs by remember { mutableStateOf(0L) }

    fun drawDotLocal(cx: Int, cy: Int, sz: Int, on: Boolean) {
        val r = (sz / 2).coerceAtLeast(0)
        for (dy in -r..r) {
            for (dx in -r..r) {
                if (dx * dx + dy * dy <= r * r + 1) {
                    val px = (cx + dx).coerceIn(0, 127)
                    val py = (cy + dy).coerceIn(0, 63)
                    KeychainBleManager.canvasPixels[py * 128 + px] = on
                }
            }
        }
    }

    fun drawLineLocal(x0: Int, y0: Int, x1: Int, y1: Int, sz: Int, on: Boolean) {
        var cx = x0.coerceIn(0, 127)
        var cy = y0.coerceIn(0, 63)
        val tx = x1.coerceIn(0, 127)
        val ty = y1.coerceIn(0, 63)
        val dx = abs(tx - cx)
        val sx = if (cx < tx) 1 else -1
        val dy = -abs(ty - cy)
        val sy = if (cy < ty) 1 else -1
        var err = dx + dy
        while (true) {
            drawDotLocal(cx, cy, sz, on)
            if (cx == tx && cy == ty) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; cx += sx }
            if (e2 <= dx) { err += dx; cy += sy }
        }
        KeychainBleManager.notifyCanvasChanged()
    }

    fun stampTextToCanvas(text: String) {
        val clean = KeychainProtocol.toOledAscii(text).trim()
        if (clean.isEmpty()) return
        undoBackup = null
        if (clearBeforeStamp) KeychainBleManager.canvasPixels.fill(false)

        val bmp = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        c.drawColor(AndroidColor.BLACK)
        val paint = Paint().apply {
            color = AndroidColor.WHITE
            isAntiAlias = false
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        var sz = 24f
        paint.textSize = sz
        while (sz > 9f && paint.measureText(clean) > 122f) {
            sz -= 1f
            paint.textSize = sz
        }
        val fm = paint.fontMetrics
        val baseline = 32f - (fm.ascent + fm.descent) / 2f
        c.drawText(clean, 64f, baseline, paint)

        for (y in 0 until 64) {
            for (x in 0 until 128) {
                val px = bmp.getPixel(x, y)
                if (AndroidColor.red(px) > 120) {
                    KeychainBleManager.canvasPixels[y * 128 + x] = true
                }
            }
        }
        bmp.recycle()
        KeychainBleManager.notifyCanvasChanged()
        KeychainBleManager.pushFullCanvas()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (undoBackup != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceElev)
                    .border(1.dp, Accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Canvas cleared", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallBtn("Undo", accent = Accent) {
                        val saved = undoBackup
                        if (saved != null) {
                            System.arraycopy(saved, 0, KeychainBleManager.canvasPixels, 0, saved.size)
                            KeychainBleManager.notifyCanvasChanged()
                            if (isConnected) KeychainBleManager.pushFullCanvas()
                        }
                        undoBackup = null
                    }
                    SmallBtn("Dismiss") { undoBackup = null }
                }
            }
        }

        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SelectPill("Brush", !erasing, isConnected, Modifier.weight(1f)) { erasing = false }
                SelectPill("Eraser", erasing, isConnected, Modifier.weight(1f)) { erasing = true }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SelectPill("Invert screen", kState.invDraw, isConnected, Modifier.weight(1f)) {
                    KeychainBleManager.sendCmd("ID,${if (kState.invDraw) 0 else 1}")
                }
                ActionPill("Clear canvas", Destructive, Modifier.weight(1f), enabled = isConnected) {
                    val hasInk = KeychainBleManager.canvasPixels.any { it }
                    if (hasInk) undoBackup = KeychainBleManager.canvasPixels.copyOf()
                    KeychainBleManager.clearLocalCanvas(pushToBle = true)
                }
            }

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (kState.invDraw) Color.White else Color.Black)
                    .border(2.dp, if (isConnected) Accent else CardBorder, RoundedCornerShape(12.dp))
                    .alpha(if (isConnected) 1f else 0.45f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(erasing, penSize, isConnected) {
                            if (!isConnected) return@pointerInput
                            detectTapGestures { offset ->
                                undoBackup = null
                                val x = ((offset.x / size.width) * 128f).roundToInt().coerceIn(0, 127)
                                val y = ((offset.y / size.height) * 64f).roundToInt().coerceIn(0, 63)
                                val sz = penSize.roundToInt()
                                drawDotLocal(x, y, sz, !erasing)
                                KeychainBleManager.notifyCanvasChanged()
                                KeychainBleManager.sendCmd("${if (erasing) "E" else "P"},$x,$y,$sz")
                            }
                        }
                        .pointerInput(erasing, penSize, isConnected) {
                            if (!isConnected) return@pointerInput
                            detectDragGestures(
                                onDragStart = { offset ->
                                    undoBackup = null
                                    val x = ((offset.x / size.width) * 128f).roundToInt().coerceIn(0, 127)
                                    val y = ((offset.y / size.height) * 64f).roundToInt().coerceIn(0, 63)
                                    val sz = penSize.roundToInt()
                                    lastPt = x to y
                                    drawDotLocal(x, y, sz, !erasing)
                                    KeychainBleManager.notifyCanvasChanged()
                                    KeychainBleManager.sendCmd("${if (erasing) "E" else "P"},$x,$y,$sz")
                                    lastSendMs = System.currentTimeMillis()
                                },
                                onDragEnd = {
                                    lastPt = null
                                    KeychainBleManager.pushFullCanvas()
                                },
                                onDragCancel = { lastPt = null },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val x = ((change.position.x / size.width) * 128f).roundToInt().coerceIn(0, 127)
                                    val y = ((change.position.y / size.height) * 64f).roundToInt().coerceIn(0, 63)
                                    val prev = lastPt ?: (x to y)
                                    if (prev.first == x && prev.second == y) return@detectDragGestures
                                    val sz = penSize.roundToInt()
                                    drawLineLocal(prev.first, prev.second, x, y, sz, !erasing)
                                    val now = System.currentTimeMillis()
                                    if (now - lastSendMs >= 24L) {
                                        KeychainBleManager.sendCmd("${if (erasing) "EL" else "L"},${prev.first},${prev.second},$x,$y,$sz")
                                        lastSendMs = now
                                    }
                                    lastPt = x to y
                                }
                            )
                        }
                ) {
                    val _v = canvasVersion
                    val pw = size.width / 128f
                    val ph = size.height / 64f
                    val fg = if (kState.invDraw) Color.Black else Color.White
                    for (y in 0 until 64) {
                        val rowOff = y * 128
                        for (x in 0 until 128) {
                            if (KeychainBleManager.canvasPixels[rowOff + x]) {
                                drawRect(
                                    color = fg,
                                    topLeft = Offset(x * pw, y * ph),
                                    size = Size(pw + 0.6f, ph + 0.6f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Brush size: ${penSize.roundToInt()}px", color = TextMuted, fontSize = 13.sp)
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = penSize,
                    onValueChange = { penSize = it },
                    enabled = isConnected,
                    valueRange = 1f..8f,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        GlassCard {
            ToggleRow(
                title = "Clear canvas before stamping text",
                sub = "Prevents new words from overlapping old drawings",
                checked = clearBeforeStamp,
                enabled = true,
                onToggle = { clearBeforeStamp = it }
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = stampText,
                onValueChange = { stampText = it },
                placeholder = { Text("Type text (e.g. BUSY)", color = TextMuted, fontSize = 14.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ActionPill("Stamp text", Accent, Modifier.weight(1f), enabled = isConnected) {
                    stampTextToCanvas(stampText)
                }
                ActionPill("Send full frame", Accent, Modifier.weight(1f), enabled = isConnected) {
                    KeychainBleManager.pushFullCanvas()
                }
            }
        }
    }
}

// =============================================================================
//  TAB 3: ALERTS (Searchable All-Apps Picker + Privacy Guard)
// =============================================================================
@Composable
private fun AlertsTab(isConnected: Boolean) {
    val ctx = LocalContext.current
    var otpGuard by remember { mutableStateOf(KeychainPrefs.isOtpGuardEnabled(ctx)) }
    var quietScreenOn by remember { mutableStateOf(KeychainPrefs.isQuietWhenScreenOn(ctx)) }
    var allowedApps by remember { mutableStateOf(KeychainPrefs.getAllowedApps(ctx)) }
    var installedApps by remember { mutableStateOf<List<AppEntry>>(KeychainPrefs.KNOWN_APPS.map { AppEntry(it.first, it.second) }) }
    var searchQuery by remember { mutableStateOf("") }
    var showAllApps by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) { loadLaunchableApps(ctx) }
    }

    val displayedApps = remember(installedApps, allowedApps, searchQuery, showAllApps) {
        val q = searchQuery.trim().lowercase()
        val base = if (q.isNotEmpty()) {
            installedApps.filter {
                it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q)
            }
        } else if (showAllApps) {
            installedApps
        } else {
            installedApps.filter { it.pkg in allowedApps || it.pkg in KeychainPrefs.POPULAR_PACKAGES }
        }
        base.sortedWith(compareByDescending<AppEntry> { it.pkg in allowedApps }.thenBy { it.label.lowercase() })
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard {
                Text("Privacy & notifications", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))

                ToggleRow(
                    title = "Hide OTP & bank alerts",
                    sub = "Blocks one-time codes, UPI PINs and bank messages",
                    checked = otpGuard,
                    onToggle = {
                        otpGuard = it
                        KeychainPrefs.setOtpGuardEnabled(ctx, it)
                    }
                )
                ToggleRow(
                    title = "Pause alerts while phone is unlocked",
                    sub = "Skip keychain notifications while you are using your phone",
                    checked = quietScreenOn,
                    onToggle = {
                        quietScreenOn = it
                        KeychainPrefs.setQuietWhenScreenOn(ctx, it)
                    }
                )

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ActionPill("Send test alert", Accent, Modifier.weight(1f), enabled = isConnected) {
                        val json = KeychainProtocol.buildNotifyJson(
                            app = "WHATSAPP",
                            title = "sac.builds",
                            msg = "Your notifications are syncing over encrypted Bluetooth.",
                            sec = 10
                        )
                        KeychainBleManager.sendNotificationJson(json)
                    }
                    ActionPill("Clear alert", Destructive, Modifier.weight(1f), enabled = isConnected) {
                        KeychainBleManager.clearNotification()
                    }
                }
            }
        }

        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Apps allowed on keychain", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("${allowedApps.size} enabled \u2022 SMS off by default", color = TextMuted, fontSize = 12.sp)
                    }
                    SmallBtn(if (showAllApps) "Popular" else "Show all (${installedApps.size})") {
                        showAllApps = !showAllApps
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = TextMuted) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextMuted)
                            }
                        }
                    },
                    placeholder = { Text("Search any installed app...", color = TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        items(displayedApps, key = { it.pkg }) { app ->
            val isAllowed = app.pkg in allowedApps
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardBg)
                    .border(1.dp, if (isAllowed) Accent.copy(alpha = 0.45f) else CardBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    app.label,
                    color = TextMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                )
                Switch(
                    checked = isAllowed,
                    onCheckedChange = {
                        KeychainPrefs.setAppAllowed(ctx, app.pkg, it)
                        allowedApps = KeychainPrefs.getAllowedApps(ctx)
                    }
                )
            }
        }
    }
}

// =============================================================================
//  TAB 4: CONFIG (Screens + Tools [Timer/Stopwatch] + Clock + Weather + Advanced)
// =============================================================================
@Composable
private fun ConfigTab(
    kState: KeychainState,
    isConnected: Boolean,
    hasBatteryOk: Boolean,
    bleStatus: BleStatus,
    logLine: String
) {
    val ctx = LocalContext.current
    var briSlider by remember(kState.brightness) { mutableStateOf(kState.brightness.toFloat()) }
    var scrollSlider by remember(kState.scrollSpd) { mutableStateOf(kState.scrollSpd.toFloat()) }
    var cityInput by remember { mutableStateOf(KeychainPrefs.getWeatherCity(ctx)) }
    var showSleepConfirm by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    fun pushFullConfig(
        use24: Boolean = kState.use24,
        nightFrom: Int = kState.nightFrom,
        nightTo: Int = kState.nightTo,
        scrollSpd: Int = kState.scrollSpd,
        city: String = cityInput
    ) {
        val safeCity = KeychainProtocol.toOledAscii(city, "BLR").take(20)
        KeychainBleManager.sendCmd(
            "CF,${kState.tzMin},${if (use24) 1 else 0},$nightFrom,$nightTo,$scrollSpd|$safeCity",
            withResponse = true
        )
    }

    val hasActiveTimer = kState.tmRun || kState.tmAlarm || (kState.tmMs in 1L until kState.tmDurMs)
    val hasStopwatch = kState.swRun || kState.swMs > 0L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // TOOLS: Timer & Stopwatch (moved from Home!)
        GlassCard {
            Text("Tools", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Timer", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    when {
                        kState.tmAlarm -> "Time's up"
                        hasActiveTimer -> formatDuration(kState.tmMs)
                        else -> "Not set"
                    },
                    color = if (kState.tmAlarm) Destructive else if (hasActiveTimer) Accent else TextMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn("30s", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("TM,S,30") }
                SmallBtn("1m", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("TM,S,60") }
                SmallBtn("5m", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("TM,S,300") }
                SmallBtn("25m", Modifier.weight(1f), enabled = isConnected) { KeychainBleManager.sendCmd("TM,S,1500") }
            }
            if (hasActiveTimer) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!kState.tmAlarm) {
                        ActionPill(
                            label = if (kState.tmRun) "Pause timer" else "Resume timer",
                            tint = Accent,
                            enabled = isConnected,
                            modifier = Modifier.weight(1f)
                        ) { KeychainBleManager.sendCmd("TM,T") }
                    }
                    ActionPill(
                        label = if (kState.tmAlarm) "Dismiss" else "Reset timer",
                        tint = Destructive,
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) { KeychainBleManager.sendCmd("TM,R") }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = CardBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stopwatch", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    formatDuration(kState.swMs, showTenth = true),
                    color = if (hasStopwatch) TextMain else TextMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ActionPill(
                    label = if (kState.swRun) "Pause" else if (hasStopwatch) "Resume" else "Start",
                    tint = Accent,
                    enabled = isConnected,
                    modifier = Modifier.weight(1f)
                ) { KeychainBleManager.sendCmd("SW,T") }
                if (hasStopwatch) {
                    ActionPill(
                        label = "Reset",
                        tint = Destructive,
                        enabled = isConnected,
                        modifier = Modifier.weight(1f)
                    ) { KeychainBleManager.sendCmd("SW,R") }
                }
            }
        }

        // DISPLAY MODES & BRIGHTNESS
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Screens & brightness", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                SmallBtn("Swap L & R", accent = Accent, enabled = isConnected) { KeychainBleManager.sendCmd("SWP", true) }
            }
            Spacer(Modifier.height(10.dp))
            ModeDropdown("Left screen", kState.modeL, isConnected) { KeychainBleManager.sendCmd("ML,$it", true) }
            Spacer(Modifier.height(8.dp))
            ModeDropdown("Right screen", kState.modeR, isConnected) { KeychainBleManager.sendCmd("MR,$it", true) }

            Spacer(Modifier.height(12.dp))
            Text("Brightness: ${(briSlider / 2.55f).roundToInt()}%", color = TextMuted, fontSize = 13.sp)
            Slider(
                value = briSlider,
                onValueChange = { briSlider = it },
                onValueChangeFinished = { KeychainBleManager.sendCmd("BR,${briSlider.roundToInt()}", true) },
                enabled = isConnected,
                valueRange = 1f..255f
            )

            ToggleRow("Mirror right face", "Flips the right eye animation horizontally", kState.mirrorRight, isConnected) {
                KeychainBleManager.sendCmd("MF,${if (it) 1 else 0}", true)
            }
            ToggleRow("Screen burn-in protection", "Gently shifts static layouts every 3 minutes", kState.burnShift, isConnected) {
                KeychainBleManager.sendCmd("BS,${if (it) 1 else 0}", true)
            }
        }

        // CLOCK, NIGHT DIM & SCROLL SPEED
        GlassCard {
            Text("Clock & text", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(6.dp))

            ToggleRow("24-hour clock", "Show 19:30 instead of 7:30 PM", kState.use24, isConnected) {
                pushFullConfig(use24 = it)
            }
            ToggleRow("Auto night dimming", "Lower screen brightness during sleep hours", kState.nightDim, isConnected) {
                KeychainBleManager.sendCmd("ND,${if (it) 1 else 0}", true)
            }

            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                HourStepper("Dim start", kState.nightFrom, isConnected, Modifier.weight(1f)) { next ->
                    pushFullConfig(nightFrom = next)
                }
                HourStepper("Dim end", kState.nightTo, isConnected, Modifier.weight(1f)) { next ->
                    pushFullConfig(nightTo = next)
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Text scroll speed: ${scrollSlider.roundToInt()} px/s", color = TextMuted, fontSize = 13.sp)
            Slider(
                value = scrollSlider,
                onValueChange = { scrollSlider = it },
                onValueChangeFinished = { pushFullConfig(scrollSpd = scrollSlider.roundToInt()) },
                enabled = isConnected,
                valueRange = 10f..60f
            )
        }

        // WEATHER
        GlassCard {
            Text("Weather city", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                singleLine = true,
                placeholder = { Text("Bengaluru", color = TextMuted, fontSize = 14.sp) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            ActionPill("Save & update weather", Accent, Modifier.fillMaxWidth(), enabled = isConnected) {
                KeychainPrefs.setWeatherCity(ctx, cityInput)
                pushFullConfig(city = cityInput)
                KeychainCompanionService.triggerWeatherSync()
            }
        }

        // POWER & BATTERY
        GlassCard {
            Text("Battery & power", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Phone background sync", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (hasBatteryOk) "Unrestricted" else "Battery optimization may pause sync",
                        color = if (hasBatteryOk) TextMuted else Accent,
                        fontSize = 12.sp
                    )
                }
                SmallBtn(if (hasBatteryOk) "Settings" else "Fix", accent = if (hasBatteryOk) TextMain else Accent) {
                    openBatterySettings(ctx)
                }
            }

            ToggleRow("Keychain eco mode", "Lower brightness and frame rate for longer battery life", kState.ecoMode, isConnected) {
                KeychainBleManager.sendCmd("EC,${if (it) 1 else 0}", true)
            }

            Spacer(Modifier.height(8.dp))
            Text("Turn off screens when idle", color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            val idleOpts = listOf(0 to "Off", 5 to "5m", 15 to "15m", 30 to "30m", 60 to "1h")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                idleOpts.forEach { (mins, lbl) ->
                    SelectPill(lbl, kState.idleOffMin == mins, isConnected, Modifier.weight(1f)) {
                        KeychainBleManager.sendCmd("IO,$mins", true)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            ActionPill("Put keychain to sleep", Destructive, Modifier.fillMaxWidth(), enabled = isConnected) {
                showSleepConfirm = true
            }
        }

        // ADVANCED (Collapsed BLE diagnostics & log moved off Home)
        GlassCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { showAdvanced = !showAdvanced },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Advanced", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Toggle advanced",
                    tint = TextMuted
                )
            }
            if (showAdvanced) {
                Spacer(Modifier.height(8.dp))
                Text("Connection status: $bleStatus", color = TextMuted, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text("Latest event: $logLine", color = TextMuted, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text("App version 1.3.0", color = TextMuted, fontSize = 12.sp)
            }
        }
    }

    if (showSleepConfirm) {
        AlertDialog(
            onDismissRequest = { showSleepConfirm = false },
            containerColor = CardBg,
            title = { Text("Put keychain to sleep?", color = TextMain) },
            text = { Text("Both screens and Bluetooth will turn off to save power. Press the button on your keychain to wake it up.", color = TextMuted, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showSleepConfirm = false
                    KeychainBleManager.sendCmd("ZZ", true)
                }) { Text("Sleep now", color = Destructive, fontSize = 14.sp) }
            },
            dismissButton = {
                TextButton(onClick = { showSleepConfirm = false }) { Text("Cancel", color = TextMain, fontSize = 14.sp) }
            }
        )
    }
}

// =============================================================================
//  STREAMLINED PAIRING DIALOG (Auto-Closes, Numbered PIN Steps, Forget Confirm)
// =============================================================================
@Composable
private fun PairDeviceDialog(
    status: BleStatus,
    connectedName: String,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scanned by KeychainBleManager.scanned.collectAsState()
    val savedMac = remember(status) { KeychainPrefs.getSavedMac(ctx) }
    val savedName = remember(status) { KeychainPrefs.getSavedName(ctx) }

    // Auto-close dialog as soon as a fresh connection completes!
    val openedWhileDisconnected = remember { status != BleStatus.CONNECTED }
    LaunchedEffect(status) {
        if (openedWhileDisconnected && status == BleStatus.CONNECTED) {
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        if (status == BleStatus.DISCONNECTED) {
            KeychainBleManager.startScan(ctx)
        }
    }

    var showForgetConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = {
            Text("Connect keychain", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (status == BleStatus.PAIRING) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceElev)
                            .border(1.dp, Accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Enter your pairing PIN", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("1. Look at your keychain screen for the 6-digit PIN.", color = TextMuted, fontSize = 13.sp)
                        Text("2. Enter that PIN in the Android pairing popup.", color = TextMuted, fontSize = 13.sp)
                        Text("3. This window closes automatically once connected.", color = TextMuted, fontSize = 13.sp)
                    }
                }

                if (status == BleStatus.CONNECTED) {
                    Text(
                        "Connected to ${connectedName.ifBlank { "Keychain" }}",
                        color = ConnectedGreen,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionPill("Disconnect", Accent, Modifier.weight(1f)) {
                            KeychainBleManager.disconnect(userInitiated = true)
                        }
                        ActionPill("Forget", Destructive, Modifier.weight(1f)) {
                            showForgetConfirm = true
                        }
                    }
                } else if (savedMac != null) {
                    Text("Saved keychain: ${savedName ?: "Keychain"}", color = TextMuted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionPill("Reconnect", Accent, Modifier.weight(1f)) {
                            KeychainBleManager.connect(ctx, savedMac, savedName)
                        }
                        ActionPill("Forget", Destructive, Modifier.weight(1f)) {
                            showForgetConfirm = true
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Nearby keychains", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    SmallBtn(if (status == BleStatus.SCANNING) "Scanning..." else "Scan again") {
                        KeychainBleManager.startScan(ctx)
                    }
                }

                if (scanned.isEmpty()) {
                    Text(
                        "Turn on your keychain and hold it close to your phone.",
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(scanned) { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceElev)
                                    .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                                    .clickable {
                                        KeychainBleManager.connect(ctx, dev.address, dev.name)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(dev.name, color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(signalStrengthLabel(dev.rssi), color = TextMuted, fontSize = 12.sp)
                                }
                                Text("Pair", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = Accent, fontSize = 14.sp) }
        }
    )

    if (showForgetConfirm) {
        AlertDialog(
            onDismissRequest = { showForgetConfirm = false },
            containerColor = CardBg,
            title = { Text("Forget this keychain?", color = TextMain) },
            text = {
                Text(
                    "This unpairs the keychain from your phone. You'll need to enter a new 6-digit PIN next time you connect.",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showForgetConfirm = false
                    KeychainBleManager.forgetDevice(ctx)
                }) { Text("Forget", color = Destructive, fontSize = 14.sp) }
            },
            dismissButton = {
                TextButton(onClick = { showForgetConfirm = false }) { Text("Cancel", color = TextMain, fontSize = 14.sp) }
            }
        )
    }
}

// =============================================================================
//  SHARED UI COMPONENTS (>= 48dp Touch Targets, >= 12sp Typography)
// =============================================================================
@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardBg)
            .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun ActionPill(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = if (enabled) 0.18f else 0.08f))
            .border(1.dp, tint.copy(alpha = if (enabled) 0.55f else 0.22f), RoundedCornerShape(12.dp))
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SelectPill(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Accent.copy(alpha = 0.2f) else SurfaceElev)
            .border(1.dp, if (selected) Accent else CardBorder, RoundedCornerShape(12.dp))
            .alpha(if (enabled) 1f else 0.42f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Accent else TextMain,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmallBtn(
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = TextMain,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElev)
            .border(1.dp, if (accent == TextMain) CardBorder else accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .alpha(if (enabled) 1f else 0.42f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    sub: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = TextMuted, fontSize = 12.sp)
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun ModeDropdown(label: String, currentMode: Int, enabled: Boolean, onPick: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val curLabel = screenModeLabel(currentMode)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextMuted, fontSize = 14.sp)
        Box {
            SmallBtn("$curLabel \u25BE", enabled = enabled) { expanded = true }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                KeychainProtocol.SCREEN_MODES.forEach { (id, _) ->
                    DropdownMenuItem(
                        text = { Text(screenModeLabel(id), fontSize = 14.sp) },
                        onClick = {
                            expanded = false
                            onPick(id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HourStepper(
    label: String,
    hour: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElev)
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .alpha(if (enabled) 1f else 0.45f)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallBtn("-", enabled = enabled) { onChange((hour + 23) % 24) }
            Text("%02d:00".format(hour), color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            SmallBtn("+", enabled = enabled) { onChange((hour + 1) % 24) }
        }
    }
}
