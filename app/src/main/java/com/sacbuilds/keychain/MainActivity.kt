package com.sacbuilds.keychain

import android.Manifest
import android.content.ComponentName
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
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val BgDark     = Color(0xFF050811)
private val CardGlass  = Color(0xFF0D1426)
private val CardBorder = Color(0x26FFFFFF)
private val SkyAccent  = Color(0xFF38BDF8)
private val IndigoAcc  = Color(0xFF818CF8)
private val Emerald    = Color(0xFF34D399)
private val Amber      = Color(0xFFFBBF24)
private val Rose       = Color(0xFFFB7185)
private val TextMain   = Color(0xFFF1F5F9)
private val TextMuted  = Color(0xFF94A3B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KeychainBleManager.init(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = SkyAccent,
                    secondary = IndigoAcc,
                    background = BgDark,
                    surface = CardGlass,
                    onBackground = TextMain,
                    onSurface = TextMain
                )
            ) {
                KeychainStudioApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        KeychainBleManager.autoReconnectIfSaved()
    }
}

private enum class StudioTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    FACES("Faces", Icons.Rounded.Face),
    CANVAS("Canvas", Icons.Rounded.Brush),
    ALERTS("Alerts", Icons.Rounded.Notifications),
    CONFIG("Config", Icons.Rounded.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeychainStudioApp() {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { KeychainPrefs(ctx) }

    val connStatus by KeychainBleManager.connStatus.collectAsState()
    val connName by KeychainBleManager.connectedName.collectAsState()
    val scanned by KeychainBleManager.scannedDevices.collectAsState()
    val st by KeychainBleManager.state.collectAsState()
    val telem by KeychainBleManager.telemetry.collectAsState()
    val tools by KeychainBleManager.tools.collectAsState()
    val logs by KeychainBleManager.logs.collectAsState()

    var currentTab by remember { mutableStateOf(StudioTab.HOME) }
    var showPairSheet by remember { mutableStateOf(false) }

    var hasBtPerm by remember { mutableStateOf(checkBlePermissions(ctx)) }
    var hasNotifPerm by remember { mutableStateOf(isNotifListenerEnabled(ctx)) }
    var hasBatteryOptOut by remember { mutableStateOf(isIgnoringBatteryOpts(ctx)) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasBtPerm = checkBlePermissions(ctx)
        if (hasBtPerm) KeychainBleManager.autoReconnectIfSaved()
    }

    // Refresh setup checklist immediately whenever user returns from Android Settings!
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasBtPerm = checkBlePermissions(ctx)
                hasNotifPerm = isNotifListenerEnabled(ctx)
                hasBatteryOptOut = isIgnoringBatteryOpts(ctx)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Toggle Draw Mode on OLED automatically when entering/leaving Canvas tab
    LaunchedEffect(currentTab, connStatus) {
        if (connStatus == BleConnStatus.CONNECTED) {
            KeychainBleManager.sendCmd("M,${if (currentTab == StudioTab.CANVAS) 1 else 0}")
        }
    }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            StudioTopBar(
                connStatus = connStatus,
                connName = connName,
                tempC = telem.tempC,
                humidity = telem.humidity,
                onPairClick = {
                    if (!hasBtPerm) {
                        permLauncher.launch(requiredBlePermissions())
                    } else {
                        showPairSheet = true
                        KeychainBleManager.startScan()
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF0A1020),
                tonalElevation = 0.dp
            ) {
                StudioTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SkyAccent,
                            selectedTextColor = SkyAccent,
                            indicatorColor = SkyAccent.copy(alpha = 0.16f),
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted
                        )
                    )
                }
            }
        }
    ) { innerPad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPad)
                .padding(horizontal = 14.dp)
        ) {
            if (!hasBtPerm || !hasNotifPerm || !hasBatteryOptOut) {
                SetupChecklistCard(
                    hasBt = hasBtPerm,
                    hasNotif = hasNotifPerm,
                    hasBattery = hasBatteryOptOut,
                    onRequestBt = { permLauncher.launch(requiredBlePermissions()) },
                    onOpenNotifSettings = {
                        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onRequestBattery = {
                        try {
                            val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${ctx.packageName}")
                            }
                            ctx.startActivity(i)
                        } catch (_: Exception) {
                            ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
            }

            if (connStatus == BleConnStatus.PAIRING) {
                GlassCard(borderColor = Amber.copy(alpha = 0.65f)) {
                    Text("Encrypted Pairing In Progress", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Amber)
                    Text(
                        "Type the 6-digit PIN glowing on your Keychain OLEDs into the Android pairing popup.",
                        fontSize = 12.sp, color = TextMain
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (currentTab) {
                    StudioTab.HOME -> HomeScreen(st, telem, logs, prefs)
                    StudioTab.FACES -> FacesScreen(st)
                    StudioTab.CANVAS -> CanvasScreen(st)
                    StudioTab.ALERTS -> AlertsScreen(prefs)
                    StudioTab.CONFIG -> ConfigScreen(st, tools, prefs)
                }
            }
        }
    }

    // BLE Pairing & Device Management Bottom Sheet
    if (showPairSheet) {
        val savedMac = KeychainBleManager.savedDeviceMac()
        val savedName = KeychainBleManager.savedDeviceName()
        ModalBottomSheet(
            onDismissRequest = {
                showPairSheet = false
                KeychainBleManager.stopScan()
            },
            containerColor = Color(0xFF0B1222)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pair Your Keychain", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextMain)
                    TextButton(onClick = { KeychainBleManager.startScan() }) {
                        Text("Rescan", color = SkyAccent)
                    }
                }
                Text(
                    "Encrypted BLE pairing — first connection asks for the 6-digit PIN shown on your OLEDs.",
                    fontSize = 12.sp, color = TextMuted
                )

                // Saved / Active Keychain Controls (Reconnect, Sticky Disconnect, Forget)
                if (!savedMac.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    GlassCard(borderColor = if (connStatus == BleConnStatus.CONNECTED) Emerald.copy(alpha = 0.5f) else CardBorder) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Saved: $savedName", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextMain)
                                Text(savedMac, fontSize = 11.sp, color = TextMuted, fontFamily = FontFamily.Monospace)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (connStatus == BleConnStatus.CONNECTED || connStatus == BleConnStatus.CONNECTING || connStatus == BleConnStatus.PAIRING) {
                                    SmallPillBtn("Disconnect", danger = true) {
                                        KeychainBleManager.disconnect()
                                    }
                                } else {
                                    SmallPillBtn("Reconnect", active = true) {
                                        showPairSheet = false
                                        KeychainBleManager.connectToMac(savedMac, savedName, autoConnect = false)
                                    }
                                }
                                SmallPillBtn("Forget", danger = true) {
                                    KeychainBleManager.forgetDevice()
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (scanned.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = SkyAccent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("Searching nearby Keychain BLE devices...", color = TextMuted, fontSize = 13.sp)
                        }
                    }
                } else {
                    scanned.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CardGlass)
                                .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    showPairSheet = false
                                    KeychainBleManager.connectToMac(dev.address, dev.name, autoConnect = false)
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(dev.name, fontWeight = FontWeight.Bold, color = TextMain)
                                Text(dev.address, fontSize = 11.sp, color = TextMuted, fontFamily = FontFamily.Monospace)
                            }
                            Text("${dev.rssi} dBm", fontSize = 12.sp, color = Emerald, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
//  Top Header & One-Tap Setup Card
// =============================================================================

@Composable
private fun StudioTopBar(
    connStatus: BleConnStatus,
    connName: String,
    tempC: Float,
    humidity: Int,
    onPairClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CardGlass)
            .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(listOf(SkyAccent, IndigoAcc))),
                contentAlignment = Alignment.Center
            ) {
                Text("BT", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = BgDark, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Keychain Studio", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextMain)
                val sub = if (tempC != 0f) "${tempC.roundToInt()}°C · ${if (humidity >= 0) "$humidity%" else "--"} · Encrypted BLE"
                else "Encrypted BLE · sac.builds"
                Text(sub, fontSize = 11.sp, color = TextMuted)
            }
        }

        val (pillColor, pillLabel) = when (connStatus) {
            BleConnStatus.CONNECTED -> Emerald to connName.ifBlank { "Live" }
            BleConnStatus.PAIRING -> Amber to "Enter PIN"
            BleConnStatus.CONNECTING -> SkyAccent to "Linking..."
            BleConnStatus.SCANNING -> SkyAccent to "Scanning"
            BleConnStatus.DISCONNECTED -> TextMuted to "Pair BLE"
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(pillColor.copy(alpha = 0.14f))
                .border(1.dp, pillColor.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                .clickable(onClick = onPairClick)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(pillColor))
            Spacer(Modifier.width(6.dp))
            Text(pillLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pillColor, maxLines = 1)
        }
    }
}

@Composable
private fun SetupChecklistCard(
    hasBt: Boolean,
    hasNotif: Boolean,
    hasBattery: Boolean,
    onRequestBt: () -> Unit,
    onOpenNotifSettings: () -> Unit,
    onRequestBattery: () -> Unit
) {
    GlassCard {
        Text("Quick 1-Time Setup", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = SkyAccent)
        Spacer(Modifier.height(6.dp))
        if (!hasBt) {
            SetupRow("1. Allow Bluetooth", "Required to connect to your Keychain", onRequestBt)
        }
        if (!hasNotif) {
            SetupRow("2. Allow Music & Alerts", "Enables instant Spotify/YT lyrics & WhatsApp alerts", onOpenNotifSettings)
        }
        if (!hasBattery) {
            SetupRow("3. Unrestricted Background", "Prevents Android from pausing sync in pocket", onRequestBattery)
        }
    }
}

@Composable
private fun SetupRow(title: String, sub: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextMain)
            Text(sub, fontSize = 11.sp, color = TextMuted)
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            modifier = Modifier.height(34.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SkyAccent.copy(alpha = 0.22f), contentColor = SkyAccent)
        ) { Text("Allow", fontSize = 12.sp) }
    }
}

// =============================================================================
//  Tab 1: Home (Presets, Live Now Playing & Lyrics Sync, Quick Peek)
// =============================================================================

@Composable
private fun HomeScreen(
    st: KeychainState,
    telem: TelemetryState,
    logs: List<String>,
    prefs: KeychainPrefs
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetChip("Desk", Modifier.weight(1f)) { KeychainBleManager.sendCmd("ML,3;MR,1;BR,160;EC,0;IO,0") }
            PresetChip("Music", Modifier.weight(1f)) { KeychainBleManager.sendCmd("ML,1;MR,2;BR,200;EC,0;SM,1;IO,0") }
            PresetChip("Night", Modifier.weight(1f)) { KeychainBleManager.sendCmd("ML,7;MR,3;BR,25;EC,1;IO,5") }
            PresetChip("Saver", Modifier.weight(1f)) { KeychainBleManager.sendCmd("BR,60;EC,1;IO,1") }
        }

        GlassCard(borderColor = if (telem.playing) SkyAccent.copy(alpha = 0.5f) else CardBorder) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val badge = when {
                    !telem.playing -> "MUSIC IDLE"
                    telem.paused -> "PAUSED"
                    telem.hasSyncedLyrics -> "SYNCED LRC"
                    telem.hasLyrics -> "PLAIN LYRICS"
                    else -> "NOW PLAYING"
                }
                Text(
                    badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SkyAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SkyAccent.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallPillBtn("FX: ${KeychainProtocol.LYRIC_ANIMS.getOrElse(st.lyricAnim) { "Slide" }}") {
                        KeychainBleManager.sendCmd("LA,${(st.lyricAnim + 1) % 3}")
                    }
                    SmallPillBtn(if (st.stayOnMusic) "Pin: ON" else "Pin: OFF", active = st.stayOnMusic) {
                        KeychainBleManager.sendCmd("SM,${if (st.stayOnMusic) 0 else 1}")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(telem.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(telem.artist, fontSize = 13.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color(0x8803060E))
                    .border(1.dp, SkyAccent.copy(alpha = 0.25f), RoundedCornerShape(13.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "\u266A ${telem.activeLyric.ifBlank { "Play music on Spotify, YT Music or Amazon Music..." }}",
                    color = Color(0xFF7DD3FC), fontFamily = FontFamily.Monospace, fontSize = 13.sp, textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val offLabel = String.format("%+.1fs", st.lyricOffsetTenths / 10f)
                SmallPillBtn("-1s", Modifier.weight(1f)) { KeychainBleManager.sendCmd("LO,-1000") }
                SmallPillBtn("-0.5s", Modifier.weight(1f)) { KeychainBleManager.sendCmd("LO,-500") }
                SmallPillBtn(offLabel, Modifier.weight(1f), active = st.lyricOffsetTenths != 0) { KeychainBleManager.sendCmd("LO,0") }
                SmallPillBtn("+0.5s", Modifier.weight(1f)) { KeychainBleManager.sendCmd("LO,500") }
                SmallPillBtn("+1s", Modifier.weight(1f)) { KeychainBleManager.sendCmd("LO,1000") }
            }
        }

        GlassCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("OLED Quick Peek (5s)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
                SmallPillBtn("Sync Time + Wx", active = true) {
                    KeychainBleManager.syncTime()
                    KeychainBleManager.syncWeather(prefs.weatherCity)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PeekTile("Lyrics", Icons.Rounded.MusicNote, Modifier.weight(1f)) { KeychainBleManager.sendCmd("PK,3") }
                PeekTile("Clock", Icons.Rounded.AccessTime, Modifier.weight(1f)) { KeychainBleManager.sendCmd("PK,1") }
                PeekTile("Weather", Icons.Rounded.WbSunny, Modifier.weight(1f)) { KeychainBleManager.sendCmd("PK,2") }
                PeekTile("Charge", Icons.Rounded.BatteryChargingFull, Modifier.weight(1f)) { KeychainBleManager.sendCmd("PK,5") }
            }
        }

        GlassCard {
            Text("Live Sync Log", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextMuted)
            Spacer(Modifier.height(6.dp))
            logs.take(5).forEach { line ->
                Text(line, fontSize = 11.sp, color = TextMuted, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// =============================================================================
//  Tab 2: Faces (Both / Left / Right + Auto Shuffle + Invert)
// =============================================================================

@Composable
private fun FacesScreen(st: KeychainState) {
    var target by remember { mutableStateOf("both") }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallPillBtn("Both OLEDs", Modifier.weight(1f), active = target == "both") { target = "both" }
                SmallPillBtn("Left (0x3C)", Modifier.weight(1f), active = target == "left") {
                    target = "left"; KeychainBleManager.sendCmd("H,0")
                }
                SmallPillBtn("Right (0x3D)", Modifier.weight(1f), active = target == "right") {
                    target = "right"; KeychainBleManager.sendCmd("H,0")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallPillBtn(
                    if (st.shuffleOn) "Auto Shuffle: ON" else "Auto Shuffle: OFF",
                    Modifier.weight(1f), active = st.shuffleOn
                ) { KeychainBleManager.sendCmd("H,${if (st.shuffleOn) 0 else 1}") }
                SmallPillBtn(
                    if (st.invFace) "Invert: ON" else "Invert: OFF",
                    Modifier.weight(1f), active = st.invFace
                ) { KeychainBleManager.sendCmd("IF,${if (st.invFace) 0 else 1}") }
            }
        }

        val faceList = st.faces.ifEmpty { KeychainProtocol.FALLBACK_FACES }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(faceList) { idx, name ->
                val isL = idx == st.faceL
                val isR = idx == st.faceR
                val active = (target == "both" && isL && isR) || (target == "left" && isL) || (target == "right" && isR)
                val badge = when {
                    isL && isR -> "L+R"
                    isL -> "LEFT"
                    isR -> "RIGHT"
                    else -> ""
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) SkyAccent.copy(alpha = 0.2f) else CardGlass)
                        .border(1.dp, if (active) SkyAccent else CardBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            when (target) {
                                "left" -> KeychainBleManager.sendCmd("H,0;FL,$idx")
                                "right" -> KeychainBleManager.sendCmd("H,0;FR,$idx")
                                else -> KeychainBleManager.sendCmd("H,0;FB,$idx")
                            }
                        }
                        .padding(vertical = 14.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(KeychainProtocol.FACE_EMOJIS[name] ?: "\uD83D\uDE42", fontSize = 26.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextMain, maxLines = 1)
                        if (badge.isNotEmpty()) {
                            Text(badge, fontSize = 10.sp, color = Emerald, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
//  Tab 3: Persistent 128x64 Touch Canvas + Throttled BLE Strokes + Text Stamp
// =============================================================================

@Composable
private fun CanvasScreen(st: KeychainState) {
    val pixels = KeychainBleManager.canvasPixels
    val version by KeychainBleManager.canvasVersion.collectAsState()
    var erasing by remember { mutableStateOf(false) }
    var penSize by remember { mutableFloatStateOf(2f) }
    var stampText by remember { mutableStateOf("") }
    var clearBeforeStamp by remember { mutableStateOf(true) }
    var lastPt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastSentPt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastSendMs by remember { mutableLongStateOf(0L) }

    fun plotCircle(cx: Int, cy: Int, r: Int, on: Boolean) {
        val rr = r * r
        for (dy in -r..r) {
            for (dx in -r..r) {
                if (dx * dx + dy * dy <= rr) {
                    val x = cx + dx; val y = cy + dy
                    if (x in 0..127 && y in 0..63) pixels[y * 128 + x] = on
                }
            }
        }
    }

    fun plotLine(x0: Int, y0: Int, x1: Int, y1: Int, size: Int, on: Boolean) {
        val r = (size / 2).coerceAtLeast(0)
        var x = x0; var y = y0
        val dx = kotlin.math.abs(x1 - x0); val sx = if (x0 < x1) 1 else -1
        val dy = -kotlin.math.abs(y1 - y0); val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            plotCircle(x, y, r, on)
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x += sx }
            if (e2 <= dx) { err += dx; y += sy }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Live 128\u00D764 OLED Canvas", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
                SmallPillBtn("Resync OLED") { KeychainBleManager.pushCurrentCanvasPixels() }
            }
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (st.invDraw) Color.White else Color.Black)
                    .border(2.dp, SkyAccent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .pointerInput(erasing, penSize) {
                        detectTapGestures { offset ->
                            val x = (offset.x / size.width * 128f).toInt().coerceIn(0, 127)
                            val y = (offset.y / size.height * 64f).toInt().coerceIn(0, 63)
                            val sz = penSize.roundToInt()
                            plotCircle(x, y, sz / 2, !erasing)
                            KeychainBleManager.bumpCanvasVersion()
                            KeychainBleManager.sendCmd("${if (erasing) "E" else "P"},$x,$y,$sz")
                        }
                    }
                    .pointerInput(erasing, penSize) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val x = (offset.x / size.width * 128f).toInt().coerceIn(0, 127)
                                val y = (offset.y / size.height * 64f).toInt().coerceIn(0, 63)
                                val sz = penSize.roundToInt()
                                lastPt = x to y
                                lastSentPt = x to y
                                lastSendMs = SystemClock.elapsedRealtime()
                                plotCircle(x, y, sz / 2, !erasing)
                                KeychainBleManager.bumpCanvasVersion()
                                KeychainBleManager.sendStroke("${if (erasing) "E" else "P"},$x,$y,$sz")
                            },
                            onDragEnd = {
                                lastPt = null
                                lastSentPt = null
                                // Guaranteed gap-free frame sync when finger lifts!
                                KeychainBleManager.pushCurrentCanvasPixels()
                            },
                            onDragCancel = {
                                lastPt = null
                                lastSentPt = null
                            },
                            onDrag = { change, _ ->
                                val x = (change.position.x / size.width * 128f).toInt().coerceIn(0, 127)
                                val y = (change.position.y / size.height * 64f).toInt().coerceIn(0, 63)
                                val prev = lastPt ?: (x to y)
                                if (prev.first != x || prev.second != y) {
                                    val sz = penSize.roundToInt()
                                    plotLine(prev.first, prev.second, x, y, sz, !erasing)
                                    lastPt = x to y
                                    KeychainBleManager.bumpCanvasVersion()

                                    // Throttle live BLE stroke packets to ~28ms so queue never overflows
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastSendMs >= 28L) {
                                        val from = lastSentPt ?: prev
                                        KeychainBleManager.sendStroke(
                                            "${if (erasing) "EL" else "L"},${from.first},${from.second},$x,$y,$sz"
                                        )
                                        lastSentPt = x to y
                                        lastSendMs = now
                                    }
                                }
                            }
                        )
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_VARIABLE")
                    val v = version
                    val cellW = size.width / 128f
                    val cellH = size.height / 64f
                    val fg = if (st.invDraw) Color.Black else Color.White
                    for (y in 0 until 64) {
                        val rowOff = y * 128
                        for (x in 0 until 128) {
                            if (pixels[rowOff + x]) {
                                drawRect(fg, Offset(x * cellW, y * cellH), Size(cellW + 0.5f, cellH + 0.5f))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallPillBtn("Brush", Modifier.weight(1f), active = !erasing) { erasing = false }
                SmallPillBtn("Eraser", Modifier.weight(1f), active = erasing) { erasing = true }
                SmallPillBtn("Invert", Modifier.weight(1f), active = st.invDraw) {
                    KeychainBleManager.sendCmd("ID,${if (st.invDraw) 0 else 1}")
                }
                SmallPillBtn("Clear", Modifier.weight(1f), danger = true) {
                    pixels.fill(false)
                    KeychainBleManager.bumpCanvasVersion()
                    KeychainBleManager.sendCmd("CLR")
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Brush ${penSize.roundToInt()}px", fontSize = 12.sp, color = TextMuted)
                Spacer(Modifier.width(10.dp))
                Slider(value = penSize, onValueChange = { penSize = it }, valueRange = 1f..8f, steps = 6, modifier = Modifier.weight(1f))
            }
        }

        // Instant Text Stamp (supports Unicode / Kannada / Hindi / Emoji via Android font rasterizer!)
        GlassCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Stamp Text to OLED", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
                SmallPillBtn(
                    if (clearBeforeStamp) "Clear First: ON" else "Layer: ON",
                    active = clearBeforeStamp
                ) { clearBeforeStamp = !clearBeforeStamp }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = stampText,
                onValueChange = { stampText = it.take(40) },
                placeholder = { Text("Type text (any language!) to stamp...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    if (stampText.isBlank()) return@Button
                    if (clearBeforeStamp) pixels.fill(false)
                    val bmp = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888)
                    val c = AndroidCanvas(bmp)
                    c.drawColor(AndroidColor.BLACK)
                    val paint = Paint().apply {
                        color = AndroidColor.WHITE
                        typeface = Typeface.DEFAULT_BOLD
                        textAlign = Paint.Align.CENTER
                        isAntiAlias = false
                    }
                    var textSz = 24f
                    paint.textSize = textSz
                    while (textSz > 9f && paint.measureText(stampText) > 120f) {
                        textSz -= 1f
                        paint.textSize = textSz
                    }
                    val fm = paint.fontMetrics
                    val baseY = 32f - (fm.ascent + fm.descent) / 2f
                    c.drawText(stampText, 64f, baseY, paint)
                    for (y in 0 until 64) {
                        for (x in 0 until 128) {
                            if (AndroidColor.red(bmp.getPixel(x, y)) > 110) {
                                pixels[y * 128 + x] = true
                            }
                        }
                    }
                    KeychainBleManager.bumpCanvasVersion()
                    KeychainBleManager.pushCurrentCanvasPixels()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = BgDark)
            ) {
                Text("Stamp & Push Frame", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// =============================================================================
//  Tab 4: Alerts (OTP Privacy Guard + App Toggle Picker + Quick Tester)
// =============================================================================

@Composable
private fun AlertsScreen(prefs: KeychainPrefs) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppToggleItem>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var quietScreenOn by remember { mutableStateOf(prefs.quietWhenScreenOn) }
    var blockOtp by remember { mutableStateOf(prefs.blockOtpAlerts) }
    var testTitle by remember { mutableStateOf("Reminder") }
    var testMsg by remember { mutableStateOf("Drink water & stretch!") }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(intent, 0)
            val allowed = prefs.getAllowedPackages()
            resolved
                .map { it.activityInfo.packageName }
                .distinct()
                .filter { it != ctx.packageName }
                .map { pkg ->
                    val label = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (_: Exception) { pkg }
                    AppToggleItem(pkg, label, allowed.contains(pkg))
                }
                .sortedWith(compareByDescending<AppToggleItem> { it.enabled }.thenBy { it.label.lowercase() })
        }
    }

    val filtered = remember(apps, search) {
        if (search.isBlank()) apps
        else apps.filter { it.label.contains(search, ignoreCase = true) || it.packageName.contains(search, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassCard {
            Text("Send Quick Alert to OLED", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = testTitle, onValueChange = { testTitle = it.take(30) },
                    label = { Text("Title") }, singleLine = true, modifier = Modifier.weight(0.42f)
                )
                OutlinedTextField(
                    value = testMsg, onValueChange = { testMsg = it.take(100) },
                    label = { Text("Message") }, singleLine = true, modifier = Modifier.weight(0.58f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { KeychainBleManager.pushNotification("REMINDER", testTitle, testMsg, sec = 12) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = BgDark)
                ) { Text("Push to OLED", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = { KeychainBleManager.dismissNotification() }) {
                    Text("Dismiss", color = Rose)
                }
            }
        }

        GlassCard(modifier = Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("OTP & Banking Privacy Guard", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Emerald)
                    Text("Blocks OTPs, 2FA codes & CVVs from glowing on OLED", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = blockOtp,
                    onCheckedChange = { blockOtp = it; prefs.blockOtpAlerts = it }
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Quiet When Phone Is Unlocked", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextMain)
                    Text("Only mirror alerts when your screen is off", fontSize = 11.sp, color = TextMuted)
                }
                Switch(
                    checked = quietScreenOn,
                    onCheckedChange = { quietScreenOn = it; prefs.quietWhenScreenOn = it }
                )
            }

            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter apps (WhatsApp, Gmail, Calendar...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(filtered, key = { it.packageName }) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.label, fontSize = 14.sp, color = TextMain, fontWeight = FontWeight.Medium)
                            Text(item.packageName, fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = item.enabled,
                            onCheckedChange = { checked ->
                                prefs.setPackageAllowed(item.packageName, checked)
                                apps = apps.map { if (it.packageName == item.packageName) it.copy(enabled = checked) else it }
                            }
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
//  Tab 5: Config (Timer/Stopwatch, Dual OLED Routing, Clock/Dim/Scroll, Power)
// =============================================================================

@Composable
private fun ConfigScreen(st: KeychainState, tools: ToolTelemetry, prefs: KeychainPrefs) {
    var bri by remember(st.brightness) { mutableFloatStateOf(st.brightness.toFloat()) }
    var scrollSpd by remember(st.scrollSpeed) { mutableFloatStateOf(st.scrollSpeed.toFloat()) }
    var cityIn by remember { mutableStateOf(prefs.weatherCity) }
    var cacheMsg by remember { mutableStateOf("") }

    fun pushDisplayPrefs(
        use24: Boolean = st.use24,
        nf: Int = st.nightFrom,
        nt: Int = st.nightTo,
        spd: Int = scrollSpd.roundToInt()
    ) {
        KeychainBleManager.sendPrefs(st.tzMin, use24, nf, nt, spd, st.city.ifBlank { cityIn })
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Timer & Stopwatch Quick Controls
        GlassCard {
            Text("Timer & Stopwatch", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallPillBtn("1m", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,60") }
                SmallPillBtn("5m", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,300") }
                SmallPillBtn("10m", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,600") }
                SmallPillBtn("25m", Modifier.weight(1f)) { KeychainBleManager.sendCmd("TM,S,1500") }
                SmallPillBtn(if (tools.ringing) "Stop" else "Reset", Modifier.weight(1f), danger = true) {
                    KeychainBleManager.sendCmd("TM,R")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallPillBtn(
                    if (tools.swRunning) "Pause Stopwatch" else "Start Stopwatch",
                    Modifier.weight(1f), active = tools.swRunning
                ) { KeychainBleManager.sendCmd("SW,T") }
                SmallPillBtn("Reset SW", danger = true) { KeychainBleManager.sendCmd("SW,R") }
            }
        }

        // Dual OLED Routing
        GlassCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Dual OLED Routing", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
                SmallPillBtn("Swap L & R", active = true) { KeychainBleManager.sendCmd("SWP") }
            }
            Spacer(Modifier.height(8.dp))
            ModeDropdown("Left OLED (0x3C)", st.modeL) { KeychainBleManager.sendCmd("ML,$it") }
            Spacer(Modifier.height(8.dp))
            ModeDropdown("Right OLED (0x3D)", st.modeR) { KeychainBleManager.sendCmd("MR,$it") }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallPillBtn("Mirror Right: ${if (st.mirrorRight) "ON" else "OFF"}", Modifier.weight(1f), active = st.mirrorRight) {
                    KeychainBleManager.sendCmd("MF,${if (st.mirrorRight) 0 else 1}")
                }
                SmallPillBtn("Burn-In Shift: ${if (st.burnShift) "ON" else "OFF"}", Modifier.weight(1f), active = st.burnShift) {
                    KeychainBleManager.sendCmd("BS,${if (st.burnShift) 0 else 1}")
                }
            }
        }

        // Clock, Night-Dim Schedule & Lyric Scroll Speed
        GlassCard {
            Text("Clock, Night-Dim & Scroll", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Clock Format", fontSize = 13.sp, color = TextMain)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallPillBtn("12-Hour", active = !st.use24) { pushDisplayPrefs(use24 = false) }
                    SmallPillBtn("24-Hour", active = st.use24) { pushDisplayPrefs(use24 = true) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HourStepper("Dim From", st.nightFrom, Modifier.weight(1f)) { pushDisplayPrefs(nf = it) }
                HourStepper("Dim Until", st.nightTo, Modifier.weight(1f)) { pushDisplayPrefs(nt = it) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Scroll ${scrollSpd.roundToInt()} px/s", fontSize = 12.sp, color = TextMuted)
                Spacer(Modifier.width(8.dp))
                Slider(
                    value = scrollSpd,
                    onValueChange = { scrollSpd = it },
                    onValueChangeFinished = { pushDisplayPrefs(spd = scrollSpd.roundToInt()) },
                    valueRange = 10f..60f,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Brightness, Idle Sleep & Power
        GlassCard {
            Text("Brightness & Battery", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${(bri / 2.55f).roundToInt()}%", fontSize = 12.sp, color = SkyAccent, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.width(8.dp))
                Slider(
                    value = bri,
                    onValueChange = { bri = it },
                    onValueChangeFinished = { KeychainBleManager.sendCmd("BR,${bri.roundToInt()}") },
                    valueRange = 1f..255f,
                    modifier = Modifier.weight(1f)
                )
            }
            Text("Idle Screen Off", fontSize = 11.sp, color = TextMuted)
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Off", 1 to "1m", 5 to "5m", 15 to "15m", 30 to "30m").forEach { (mins, lbl) ->
                    SmallPillBtn(lbl, Modifier.weight(1f), active = st.idleOffMin == mins) {
                        KeychainBleManager.sendCmd("IO,$mins")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallPillBtn("Eco Mode: ${if (st.ecoMode) "ON" else "OFF"}", Modifier.weight(1f), active = st.ecoMode) {
                    KeychainBleManager.sendCmd("EC,${if (st.ecoMode) 0 else 1}")
                }
                SmallPillBtn("Night Dim: ${if (st.nightDim) "ON" else "OFF"}", Modifier.weight(1f), active = st.nightDim) {
                    KeychainBleManager.sendCmd("ND,${if (st.nightDim) 0 else 1}")
                }
                SmallPillBtn("Deep Sleep", danger = true) { KeychainBleManager.sendCmd("ZZ") }
            }
        }

        // Weather City & Offline Lyric Cache
        GlassCard {
            Text("Weather City (Open-Meteo)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = cityIn, onValueChange = { cityIn = it.take(30) },
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { KeychainBleManager.syncWeather(cityIn) },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = BgDark)
                ) { Text("Sync", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(cacheMsg.ifBlank { "Offline 0ms lyric cache enabled" }, fontSize = 12.sp, color = TextMuted)
                TextButton(onClick = {
                    val n = prefs.clearLyricsCache()
                    cacheMsg = "Cleared $n cached songs"
                }) { Text("Clear Cache", color = Rose) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HourStepper(label: String, hour: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(Color(0x8803060E))
            .border(1.dp, CardBorder, RoundedCornerShape(11.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(label, fontSize = 10.sp, color = TextMuted)
            Text(String.format("%02d:00", hour), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextMain, fontFamily = FontFamily.Monospace)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallPillBtn("-") { onChange((hour + 23) % 24) }
            SmallPillBtn("+") { onChange((hour + 1) % 24) }
        }
    }
}

// =============================================================================
//  Reusable UI Components & Permission Helpers
// =============================================================================

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CardBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardGlass)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .padding(14.dp),
        content = content
    )
}

@Composable
private fun PresetChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CardGlass)
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextMain) }
}

@Composable
private fun SmallPillBtn(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        danger -> Rose.copy(alpha = 0.16f)
        active -> SkyAccent.copy(alpha = 0.2f)
        else -> Color(0x16FFFFFF)
    }
    val fg = when {
        danger -> Rose
        active -> SkyAccent
        else -> TextMain
    }
    val bd = when {
        danger -> Rose.copy(alpha = 0.45f)
        active -> SkyAccent.copy(alpha = 0.6f)
        else -> CardBorder
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, bd, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1) }
}

@Composable
private fun PeekTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0x14FFFFFF))
            .border(1.dp, CardBorder, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = SkyAccent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, color = TextMain)
    }
}

@Composable
private fun ModeDropdown(label: String, currentIdx: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, fontSize = 11.sp, color = TextMuted)
        Spacer(Modifier.height(4.dp))
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0x8803060E))
                    .border(1.dp, CardBorder, RoundedCornerShape(11.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(KeychainProtocol.SCREEN_MODES.getOrElse(currentIdx) { "Auto Cycle" }, color = TextMain, fontSize = 14.sp)
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = TextMuted)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                KeychainProtocol.SCREEN_MODES.forEachIndexed { idx, modeName ->
                    DropdownMenuItem(
                        text = { Text(modeName) },
                        onClick = { expanded = false; onSelect(idx) }
                    )
                }
            }
        }
    }
}

private fun requiredBlePermissions(): Array<String> = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(Manifest.permission.BLUETOOTH_SCAN)
        add(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

private fun checkBlePermissions(ctx: Context): Boolean {
    return requiredBlePermissions().all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }
}

private fun isNotifListenerEnabled(ctx: Context): Boolean {
    val enabled = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
    val expected = ComponentName(ctx, KeychainCompanionService::class.java).flattenToString()
    return enabled.contains(expected)
}

private fun isIgnoringBatteryOpts(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}
