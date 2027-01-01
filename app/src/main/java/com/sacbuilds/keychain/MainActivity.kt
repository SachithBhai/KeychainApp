package com.sacbuilds.keychain

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlin.math.abs
import kotlin.math.roundToInt

private val BgDark     = Color(0xFF050811)
private val CardBg     = Color(0xFF0E1526)
private val CardBorder = Color(0x26FFFFFF)
private val Accent     = Color(0xFF38BDF8)
private val Accent2    = Color(0xFF818CF8)
private val Emerald    = Color(0xFF34D399)
private val Amber      = Color(0xFFFBBF24)
private val Rose       = Color(0xFFFB7185)
private val TextMain   = Color(0xFFF1F5F9)
private val TextMuted  = Color(0xFF94A3B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KeychainBleManager.init(applicationContext)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    secondary = Accent2,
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

@Composable
fun KeychainStudioApp() {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val bleStatus by KeychainBleManager.status.collectAsState()
    val connectedName by KeychainBleManager.connectedName.collectAsState()
    val kState by KeychainBleManager.state.collectAsState()
    val logLine by KeychainBleManager.logLine.collectAsState()

    var currentTab by remember { mutableStateOf(0) }
    var showPairDialog by remember { mutableStateOf(false) }

    var hasBlePerm by remember { mutableStateOf(KeychainBleManager.hasBlePermissions(ctx)) }
    var hasNotifPerm by remember { mutableStateOf(KeychainCompanionService.isListenerEnabled(ctx)) }

    // Instant permission & auto-reconnect refresh when returning from Android Settings!
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasBlePerm = KeychainBleManager.hasBlePermissions(ctx)
                hasNotifPerm = KeychainCompanionService.isListenerEnabled(ctx)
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

    // Automatically toggle OLED live draw mode when entering/leaving Canvas tab
    LaunchedEffect(currentTab, bleStatus) {
        if (bleStatus == BleStatus.CONNECTED) {
            KeychainBleManager.sendCmd("M,${if (currentTab == 2) 1 else 0}")
        }
    }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            StudioTopBar(
                status = bleStatus,
                deviceName = connectedName.ifBlank { kState.deviceName },
                onPairClick = {
                    if (!hasBlePerm) requestAllPermissions()
                    showPairDialog = true
                }
            )
        },
        bottomBar = {
            StudioBottomBar(selected = currentTab, onSelect = { currentTab = it })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF071024), BgDark))
                )
        ) {
            if (!hasBlePerm || !hasNotifPerm) {
                SetupChecklistCard(
                    hasBle = hasBlePerm,
                    hasNotif = hasNotifPerm,
                    onGrantBle = { requestAllPermissions() },
                    onGrantNotif = {
                        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (currentTab) {
                    0 -> HomeTab(kState, bleStatus, logLine)
                    1 -> FacesTab(kState)
                    2 -> CanvasTab(kState)
                    3 -> AlertsTab()
                    4 -> ConfigTab(kState)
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
    val dotColor = when (status) {
        BleStatus.CONNECTED -> Emerald
        BleStatus.PAIRING -> Amber
        BleStatus.CONNECTING, BleStatus.SCANNING -> Accent
        BleStatus.DISCONNECTED -> Color(0xFF64748B)
    }
    val statusLabel = when (status) {
        BleStatus.CONNECTED -> deviceName
        BleStatus.PAIRING -> "Enter OLED PIN"
        BleStatus.CONNECTING -> "Connecting..."
        BleStatus.SCANNING -> "Scanning..."
        BleStatus.DISCONNECTED -> "Pair BLE"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_logo),
                contentDescription = "sac.builds logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .border(1.dp, CardBorder, RoundedCornerShape(11.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    "Keychain Studio",
                    color = TextMain,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    "sac.builds \u2022 Encrypted BLE",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (status == BleStatus.CONNECTED) Color(0x1F34D399) else CardBg)
                .border(
                    1.dp,
                    if (status == BleStatus.CONNECTED) Color(0x6634D399) else CardBorder,
                    RoundedCornerShape(999.dp)
                )
                .clickable(onClick = onPairClick)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                statusLabel,
                color = if (status == BleStatus.CONNECTED) Emerald else TextMain,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudioBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val tabs = listOf(
        "Home" to "\uD83C\uDFB5",
        "Faces" to "\uD83D\uDC40",
        "Canvas" to "\uD83C\uDFA8",
        "Alerts" to "\uD83D\uDD14",
        "Config" to "\u2699"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .background(Color(0xFF0A1020))
            .border(1.dp, CardBorder)
            .padding(vertical = 6.dp, horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        tabs.forEachIndexed { idx, (label, icon) ->
            val on = idx == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) Color(0x2638BDF8) else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(icon, fontSize = 16.sp)
                Text(
                    label,
                    fontSize = 10.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) Accent else TextMuted
                )
            }
        }
    }
}

@Composable
private fun SetupChecklistCard(
    hasBle: Boolean,
    hasNotif: Boolean,
    onGrantBle: () -> Unit,
    onGrantNotif: () -> Unit
) {
    GlassCard(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
        Text("Quick One-Time Setup", color = Amber, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!hasBle) {
                ActionPill("1. Allow Bluetooth", Accent, Modifier.weight(1f), onGrantBle)
            }
            if (!hasNotif) {
                ActionPill("2. Allow Music & Alerts", Accent2, Modifier.weight(1f), onGrantNotif)
            }
        }
    }
}

// =============================================================================
//  TAB 0: HOME (Live Lyrics + Hindi->EN Toggle + Quick Peek + Timer)
// =============================================================================
@Composable
private fun HomeTab(kState: KeychainState, status: BleStatus, logLine: String) {
    val ctx = LocalContext.current
    var lyricMode by remember { mutableStateOf(KeychainPrefs.getLyricLangMode(ctx)) }
    val animLabels = listOf("Slide", "Type", "Wave")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Now Playing & Live Lyrics Card
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("\uD83C\uDFB5 Live Music & Lyrics", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                val badge = when {
                    !kState.musicActive -> "IDLE"
                    kState.musicPaused -> "PAUSED"
                    kState.hasSyncedLyrics -> "SYNCED LRC"
                    kState.hasLyrics -> "LYRICS"
                    else -> "PLAYING"
                }
                Text(
                    badge,
                    color = if (kState.musicActive) Accent else TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(kState.songTitle, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(kState.songArtist, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF04070F))
                    .border(1.dp, Color(0x4038BDF8), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    kState.activeLyric,
                    color = Accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(10.dp))
            Text("Hindi / Foreign Lyrics Mode", color = TextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                LyricLangMode.values().forEach { mode ->
                    val on = lyricMode == mode
                    SelectPill(
                        label = mode.label,
                        selected = on,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            lyricMode = mode
                            KeychainPrefs.setLyricLangMode(ctx, mode)
                            KeychainCompanionService.repushCurrentTrackLyrics()
                        }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn("-0.5s") { KeychainBleManager.sendCmd("LO,-500") }
                    val sec = kState.lyricOffsetDeci / 10.0
                    SmallBtn("${if (sec > 0) "+" else ""}${"%.1f".format(sec)}s") {
                        KeychainBleManager.sendCmd("LO,0")
                    }
                    SmallBtn("+0.5s") { KeychainBleManager.sendCmd("LO,500") }
                }
                SmallBtn("FX: ${animLabels.getOrElse(kState.lyricAnim) { "Slide" }}") {
                    KeychainBleManager.sendCmd("LA,${(kState.lyricAnim + 1) % 3}")
                }
            }
        }

        // Quick 5s OLED Peek + Sync
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quick OLED Peek (5s)", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                SmallBtn("Sync Time + Wx", accent = Emerald) {
                    KeychainBleManager.sendTimeSync()
                    KeychainCompanionService.triggerWeatherSync()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn("Clock", Modifier.weight(1f)) { KeychainBleManager.sendCmd("PK,1") }
                SmallBtn("Weather", Modifier.weight(1f)) { KeychainBleManager.sendCmd("PK,2") }
                SmallBtn("Lyrics", Modifier.weight(1f)) { KeychainBleManager.sendCmd("PK,3") }
                SmallBtn("Charge", Modifier.weight(1f), Emerald) { KeychainBleManager.sendCmd("PK,5") }
            }
        }

        // Timer & Stopwatch Card
        GlassCard {
            Text("\u23F1 Timer & Stopwatch", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn("30s", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,30") }
                SmallBtn("1m", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,60") }
                SmallBtn("5m", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,300") }
                SmallBtn("25m", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,1500") }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn(if (kState.tmRun) "Pause Timer" else "Resume Timer", Modifier.weight(1f), Accent) {
                    KeychainBleManager.sendCmd("TM,T")
                }
                SmallBtn("Reset Timer", Modifier.weight(1f), Rose) {
                    KeychainBleManager.sendCmd("TM,R")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SmallBtn(if (kState.swRun) "Pause SW" else "Start Stopwatch", Modifier.weight(1f), Accent2) {
                    KeychainBleManager.sendCmd("SW,T")
                }
                SmallBtn("Reset SW", Modifier.weight(1f), Rose) {
                    KeychainBleManager.sendCmd("SW,R")
                }
            }
        }

        // Status footer
        Text(
            "BLE: $status \u2022 $logLine",
            color = TextMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

// =============================================================================
//  TAB 1: FACES (Disables Shuffle on Direct Pick + Left/Right/Both)
// =============================================================================
@Composable
private fun FacesTab(kState: KeychainState) {
    var target by remember { mutableStateOf("both") } // both, left, right
    val emojiMap = mapOf(
        "Flame" to "\uD83D\uDD25", "Angry" to "\uD83D\uDE20", "Smile" to "\uD83D\uDE0A",
        "Gengar" to "\uD83D\uDC7B", "Headlights" to "\uD83D\uDE97", "Kiss" to "\uD83D\uDE18",
        "Lighteyes" to "\uD83D\uDCA1", "Sleepy" to "\uD83D\uDE34", "Smirkcry" to "\uD83D\uDE22",
        "Sneezing" to "\uD83E\uDD27", "Wheel" to "\uD83C\uDFA2", "Glitch_eye" to "\uD83D\uDC41",
        "Love" to "\uD83D\uDC96", "Meteor" to "\uD83C\uDF20"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SelectPill("Both", target == "both", Modifier.weight(1f)) { target = "both" }
                SelectPill("Left", target == "left", Modifier.weight(1f)) { target = "left" }
                SelectPill("Right", target == "right", Modifier.weight(1f)) { target = "right" }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SelectPill("Shuffle: ${if (kState.shuffleOn) "ON" else "OFF"}", kState.shuffleOn, Modifier.weight(1f)) {
                    KeychainBleManager.sendCmd("H,${if (kState.shuffleOn) 0 else 1}")
                }
                SelectPill("Invert: ${if (kState.invFace) "ON" else "OFF"}", kState.invFace, Modifier.weight(1f)) {
                    KeychainBleManager.sendCmd("IF,${if (kState.invFace) 0 else 1}")
                }
            }
        }

        val rows = kState.faces.withIndex().chunked(3)
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (idx, name) ->
                    val active = when (target) {
                        "left" -> idx == kState.faceL
                        "right" -> idx == kState.faceR
                        else -> idx == kState.faceL && idx == kState.faceR
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) Color(0x2B38BDF8) else CardBg)
                            .border(1.dp, if (active) Accent else CardBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                // Turn off Auto Shuffle so user's explicit face choice sticks!
                                if (kState.shuffleOn) KeychainBleManager.sendCmd("H,0")
                                val cmd = when (target) {
                                    "left" -> "FL,$idx"
                                    "right" -> "FR,$idx"
                                    else -> "FB,$idx"
                                }
                                KeychainBleManager.sendCmd(cmd, withResponse = true)
                            }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(emojiMap[name] ?: "\uD83D\uDE42", fontSize = 24.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(name, color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        val tag = when {
                            idx == kState.faceL && idx == kState.faceR -> "L+R"
                            idx == kState.faceL -> "Left"
                            idx == kState.faceR -> "Right"
                            else -> ""
                        }
                        if (tag.isNotEmpty()) {
                            Text(tag, color = Accent, fontSize = 9.sp)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// =============================================================================
//  TAB 2: CANVAS (Persistent Across Tabs + Throttled Drag + Clear-First Stamp)
// =============================================================================
@Composable
private fun CanvasTab(kState: KeychainState) {
    val canvasVersion by KeychainBleManager.canvasVersion.collectAsState()
    var erasing by remember { mutableStateOf(false) }
    var penSize by remember { mutableStateOf(2f) }
    var stampText by remember { mutableStateOf("") }
    var clearBeforeStamp by remember { mutableStateOf(true) }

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
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SelectPill("Brush", !erasing, Modifier.weight(1f)) { erasing = false }
                SelectPill("Eraser", erasing, Modifier.weight(1f)) { erasing = true }
                SelectPill("Invert", kState.invDraw, Modifier.weight(1f)) {
                    KeychainBleManager.sendCmd("ID,${if (kState.invDraw) 0 else 1}")
                }
                SmallBtn("Clear", accent = Rose) { KeychainBleManager.clearLocalCanvas(pushToBle = true) }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (kState.invDraw) Color.White else Color.Black)
                    .border(2.dp, Accent, RoundedCornerShape(10.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(erasing, penSize) {
                            detectTapGestures { offset ->
                                val x = ((offset.x / size.width) * 128f).roundToInt().coerceIn(0, 127)
                                val y = ((offset.y / size.height) * 64f).roundToInt().coerceIn(0, 63)
                                val sz = penSize.roundToInt()
                                drawDotLocal(x, y, sz, !erasing)
                                KeychainBleManager.notifyCanvasChanged()
                                KeychainBleManager.sendCmd("${if (erasing) "E" else "P"},$x,$y,$sz")
                            }
                        }
                        .pointerInput(erasing, penSize) {
                            detectDragGestures(
                                onDragStart = { offset ->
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
                                    // Full-frame sync on finger lift guarantees zero gaps even after super-fast scribbles!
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
                    // Read canvasVersion to recompose on pixel updates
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

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Brush ${penSize.roundToInt()}px", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = penSize,
                    onValueChange = { penSize = it },
                    valueRange = 1f..8f,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Text Stamp Card with Clear-First toggle
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stamp Text to OLED", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Clear First", color = TextMuted, fontSize = 11.sp)
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = clearBeforeStamp, onCheckedChange = { clearBeforeStamp = it })
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = stampText,
                onValueChange = { stampText = it },
                placeholder = { Text("e.g. BUSY / SAC.BUILDS", color = TextMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ActionPill("Stamp & Push", Accent, Modifier.weight(1f)) {
                    stampTextToCanvas(stampText)
                }
                ActionPill("Sync Full Frame", Emerald, Modifier.weight(1f)) {
                    KeychainBleManager.pushFullCanvas()
                }
            }
        }
    }
}

// =============================================================================
//  TAB 3: ALERTS (OTP & Banking Guard + App Filter List)
// =============================================================================
@Composable
private fun AlertsTab() {
    val ctx = LocalContext.current
    var otpGuard by remember { mutableStateOf(KeychainPrefs.isOtpGuardEnabled(ctx)) }
    var quietScreenOn by remember { mutableStateOf(KeychainPrefs.isQuietWhenScreenOn(ctx)) }
    var allowedApps by remember { mutableStateOf(KeychainPrefs.getAllowedApps(ctx)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Text("\uD83D\uDEE1 Privacy & Alert Controls", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))

            ToggleRow(
                title = "OTP & Banking Privacy Guard",
                sub = "Blocks bank OTPs, UPI PINs & debit alerts from OLED",
                checked = otpGuard,
                onToggle = {
                    otpGuard = it
                    KeychainPrefs.setOtpGuardEnabled(ctx, it)
                }
            )
            ToggleRow(
                title = "Quiet While Using Phone",
                sub = "Skip OLED alerts while phone screen is unlocked",
                checked = quietScreenOn,
                onToggle = {
                    quietScreenOn = it
                    KeychainPrefs.setQuietWhenScreenOn(ctx, it)
                }
            )

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ActionPill("Send Test Alert", Accent, Modifier.weight(1f)) {
                    val json = KeychainProtocol.buildNotifyJson(
                        app = "WHATSAPP",
                        title = "sac.builds",
                        msg = "Encrypted BLE alerts working smoothly!",
                        sec = 10
                    )
                    KeychainBleManager.sendNotificationJson(json)
                }
                ActionPill("Clear OLED Alert", Rose, Modifier.weight(1f)) {
                    KeychainBleManager.clearNotification()
                }
            }
        }

        GlassCard {
            Text("Allowed Apps", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("SMS is OFF by default for OTP safety", color = TextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            KeychainPrefs.KNOWN_APPS.forEach { (pkg, label) ->
                val isAllowed = pkg in allowedApps
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = TextMain, fontSize = 13.sp)
                    Switch(
                        checked = isAllowed,
                        onCheckedChange = {
                            KeychainPrefs.setAppAllowed(ctx, pkg, it)
                            allowedApps = KeychainPrefs.getAllowedApps(ctx)
                        }
                    )
                }
            }
        }
    }
}

// =============================================================================
//  TAB 4: CONFIG (Full Firmware Settings: 24h, Night Hours, Scroll, Idle, Sleep)
// =============================================================================
@Composable
private fun ConfigTab(kState: KeychainState) {
    val ctx = LocalContext.current
    var briSlider by remember(kState.brightness) { mutableStateOf(kState.brightness.toFloat()) }
    var scrollSlider by remember(kState.scrollSpd) { mutableStateOf(kState.scrollSpd.toFloat()) }
    var cityInput by remember { mutableStateOf(KeychainPrefs.getWeatherCity(ctx)) }
    var showSleepConfirm by remember { mutableStateOf(false) }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dual OLED Modes
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dual OLED Screen Modes", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                SmallBtn("Swap L & R", accent = Accent) { KeychainBleManager.sendCmd("SWP", true) }
            }
            Spacer(Modifier.height(8.dp))
            ModeDropdown("Left OLED", kState.modeL) { KeychainBleManager.sendCmd("ML,$it", true) }
            Spacer(Modifier.height(6.dp))
            ModeDropdown("Right OLED", kState.modeR) { KeychainBleManager.sendCmd("MR,$it", true) }

            Spacer(Modifier.height(10.dp))
            Text("Brightness: ${(briSlider / 2.55f).roundToInt()}%", color = TextMuted, fontSize = 12.sp)
            Slider(
                value = briSlider,
                onValueChange = { briSlider = it },
                onValueChangeFinished = { KeychainBleManager.sendCmd("BR,${briSlider.roundToInt()}", true) },
                valueRange = 1f..255f
            )

            ToggleRow("Mirror Right Face", "Flips right eye animation horizontally", kState.mirrorRight) {
                KeychainBleManager.sendCmd("MF,${if (it) 1 else 0}", true)
            }
            ToggleRow("OLED Burn-In Pixel Shift", "Shifts static HUD by 1px every 3 min", kState.burnShift) {
                KeychainBleManager.sendCmd("BS,${if (it) 1 else 0}", true)
            }
        }

        // Clock, Night Dim Hours & Scroll Speed
        GlassCard {
            Text("Clock, Night Dim & Marquee", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))

            ToggleRow("24-Hour Clock Format", "Show 19:30 instead of 7:30 PM", kState.use24) {
                pushFullConfig(use24 = it)
            }
            ToggleRow("Auto Night Dimming", "Ultra-low contrast during sleep hours", kState.nightDim) {
                KeychainBleManager.sendCmd("ND,${if (it) 1 else 0}", true)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                HourStepper("Dim Start", kState.nightFrom, Modifier.weight(1f)) { next ->
                    pushFullConfig(nightFrom = next)
                }
                HourStepper("Dim End", kState.nightTo, Modifier.weight(1f)) { next ->
                    pushFullConfig(nightTo = next)
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Marquee Scroll Speed: ${scrollSlider.roundToInt()} px/s", color = TextMuted, fontSize = 12.sp)
            Slider(
                value = scrollSlider,
                onValueChange = { scrollSlider = it },
                onValueChangeFinished = { pushFullConfig(scrollSpd = scrollSlider.roundToInt()) },
                valueRange = 10f..60f
            )
        }

        // Weather City
        GlassCard {
            Text("Weather City (Open-Meteo, Free)", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                singleLine = true,
                placeholder = { Text("Bengaluru", color = TextMuted) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            ActionPill("Save & Push Weather Now", Emerald, Modifier.fillMaxWidth()) {
                KeychainPrefs.setWeatherCity(ctx, cityInput)
                pushFullConfig(city = cityInput)
                KeychainCompanionService.triggerWeatherSync()
            }
        }

        // Power & Idle Auto-Off
        GlassCard {
            Text("Battery & Power", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            ToggleRow("Eco Power Mode", "Caps brightness & lowers FPS for longer battery", kState.ecoMode) {
                KeychainBleManager.sendCmd("EC,${if (it) 1 else 0}", true)
            }

            Spacer(Modifier.height(6.dp))
            Text("Idle Auto-Off Screen", color = TextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            val idleOpts = listOf(0 to "Off", 5 to "5m", 10 to "10m", 15 to "15m", 30 to "30m", 60 to "60m")
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                idleOpts.forEach { (mins, lbl) ->
                    SelectPill(lbl, kState.idleOffMin == mins, Modifier.weight(1f)) {
                        KeychainBleManager.sendCmd("IO,$mins", true)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            ActionPill("Put Keychain into Deep Sleep", Rose, Modifier.fillMaxWidth()) {
                showSleepConfirm = true
            }
        }
    }

    if (showSleepConfirm) {
        AlertDialog(
            onDismissRequest = { showSleepConfirm = false },
            containerColor = CardBg,
            title = { Text("Deep Sleep Keychain?", color = TextMain) },
            text = { Text("Both OLEDs and BLE will turn off to save battery. Press button D2 on your keychain to wake it back up.", color = TextMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showSleepConfirm = false
                    KeychainBleManager.sendCmd("ZZ", true)
                }) { Text("Sleep Now", color = Rose) }
            },
            dismissButton = {
                TextButton(onClick = { showSleepConfirm = false }) { Text("Cancel", color = TextMain) }
            }
        )
    }
}

// =============================================================================
//  BLE PAIR / DISCONNECT / FORGET DIALOG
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

    LaunchedEffect(Unit) {
        if (status == BleStatus.DISCONNECTED) {
            KeychainBleManager.startScan(ctx)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = {
            Text("Encrypted BLE Pairing", color = TextMain, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (status == BleStatus.PAIRING) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x26FBBF24))
                            .border(1.dp, Amber, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            "Look at your Keychain OLED and type the 6-digit BLE PAIR PIN into Android's pairing prompt!",
                            color = Amber,
                            fontSize = 12.sp
                        )
                    }
                }

                if (status == BleStatus.CONNECTED) {
                    Text("Connected to $connectedName", color = Emerald, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionPill("Disconnect", Amber, Modifier.weight(1f)) {
                            KeychainBleManager.disconnect(userInitiated = true)
                        }
                        ActionPill("Forget", Rose, Modifier.weight(1f)) {
                            KeychainBleManager.forgetDevice(ctx)
                        }
                    }
                } else if (savedMac != null) {
                    Text("Saved: ${savedName ?: savedMac}", color = TextMuted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionPill("Reconnect", Accent, Modifier.weight(1f)) {
                            KeychainBleManager.connect(ctx, savedMac, savedName)
                        }
                        ActionPill("Forget", Rose, Modifier.weight(1f)) {
                            KeychainBleManager.forgetDevice(ctx)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Nearby Keychains", color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    SmallBtn(if (status == BleStatus.SCANNING) "Scanning..." else "Scan") {
                        KeychainBleManager.startScan(ctx)
                    }
                }

                if (scanned.isEmpty()) {
                    Text(
                        "Power on your XIAO ESP32-C3 keychain with keychain_ble.ino flashed.",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(scanned) { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF070C18))
                                    .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        KeychainBleManager.connect(ctx, dev.address, dev.name)
                                    }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(dev.name, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(dev.address, color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                Text("${dev.rssi} dBm", color = Accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = Accent) }
        }
    )
}

// =============================================================================
//  Shared UI Components
// =============================================================================
@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardBg)
            .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
        content = content
    )
}

@Composable
private fun ActionPill(label: String, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.2f))
            .border(1.dp, tint.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = tint, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun SelectPill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Accent.copy(alpha = 0.22f) else Color(0xFF090F1E))
            .border(1.dp, if (selected) Accent else CardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Accent else TextMuted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun SmallBtn(label: String, modifier: Modifier = Modifier, accent: Color = TextMain, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF151F36))
            .border(1.dp, if (accent == TextMain) CardBorder else accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = TextMuted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
private fun ModeDropdown(label: String, currentMode: Int, onPick: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val curLabel = KeychainProtocol.SCREEN_MODES.firstOrNull { it.first == currentMode }?.second ?: "Auto Cycle"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextMuted, fontSize = 13.sp)
        Box {
            SmallBtn("$curLabel \u25BE") { expanded = true }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                KeychainProtocol.SCREEN_MODES.forEach { (id, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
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
private fun HourStepper(label: String, hour: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF090F1E))
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = TextMuted, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallBtn("-") { onChange((hour + 23) % 24) }
            Text("%02d:00".format(hour), color = TextMain, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            SmallBtn("+") { onChange((hour + 1) % 24) }
        }
    }
}
