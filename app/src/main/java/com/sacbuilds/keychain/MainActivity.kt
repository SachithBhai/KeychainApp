package com.sacbuilds.keychain

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// =============================================================================
//  Nothing OS × Liquid Glass Design Tokens
// =============================================================================
private val BgDeep = Color(0xFF000000)
private val GlassSurface = Color(0x11FFFFFF)
private val GlassSurfaceElevated = Color(0x1BFFFFFF)
private val GlassDockBg = Color(0xE00A0B0E)
private val GlassBorderTop = Color(0x3BFFFFFF)
private val GlassBorderBottom = Color(0x12FFFFFF)
private val TextPrimary = Color(0xFFFAFAFA)
private val TextSecondary = Color(0xFFB4B6BC)
private val TextMuted = Color(0xFF7B7E85)

// Nothing OS Signature Palette: Pure White (primary/active), Nothing Red (accent/controls), Green (connected only)
private val NothingWhite = Color(0xFFFFFFFF)
private val NothingRed = Color(0xFFD71921)
private val AccentGreen = Color(0xFF30D158)

private val KeychainColors = darkColorScheme(
    primary = NothingWhite,
    secondary = NothingRed,
    background = BgDeep,
    surface = Color(0xFF0C0D10),
    onPrimary = Color.Black,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    error = NothingRed
)

private data class AppEntry(val pkg: String, val label: String)

private fun isNotificationAccessGranted(ctx: Context): Boolean {
    val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
    val cn = ComponentName(ctx, KeychainCompanionService::class.java).flattenToString()
    return flat.contains(cn) || flat.contains(ctx.packageName)
}

private fun isBatteryOptimizationIgnored(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

private fun hasBlePermissions(ctx: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= 31) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}

private fun loadInstalledApps(ctx: Context): List<AppEntry> {
    val map = LinkedHashMap<String, String>()
    for ((pkg, label) in KeychainPrefs.PRESET_APPS) map[pkg] = label
    try {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == ctx.packageName) continue
            val lbl = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
            if (!map.containsKey(pkg)) map[pkg] = lbl
        }
    } catch (_: Exception) {}
    return map.entries.map { AppEntry(it.key, it.value) }.sortedBy { it.label.lowercase(Locale.US) }
}

// Holds an unscaled 128x(64*N) vertical OLED sprite strip extracted from Arduino .h headers
private data class FaceSprite(
    val sheet: ImageBitmap,
    val frameCount: Int,
    val frameH: Int
)

private object FaceBitmapCache {
    private val cache = HashMap<String, FaceSprite?>()

    fun load(ctx: Context, faceName: String): FaceSprite? {
        val key = faceName.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "")
        if (cache.containsKey(key)) return cache[key]
        val resId = ctx.resources.getIdentifier("face_$key", "drawable", ctx.packageName)
        val sprite = if (resId != 0) {
            try {
                val opts = BitmapFactory.Options().apply { inScaled = false }
                val bmp = BitmapFactory.decodeResource(ctx.resources, resId, opts)
                if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                    val frameH = (bmp.width / 2).coerceAtLeast(1)
                    val count = (bmp.height / frameH).coerceAtLeast(1)
                    FaceSprite(bmp.asImageBitmap(), count, frameH)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        cache[key] = sprite
        return sprite
    }
}

class MainActivity : ComponentActivity() {
    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasBlePermissions(this)) {
            KeychainBleManager.autoReconnectIfSaved()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KeychainBleManager.init(this)
        try {
            val svcIntent = Intent(this, KeychainCompanionService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(svcIntent) else startService(svcIntent)
        } catch (_: Exception) {}

        setContent {
            MaterialTheme(colorScheme = KeychainColors) {
                KeychainStudioApp(onRequestPermissions = { requestAppPermissions() })
            }
        }
    }

    private fun requestAppPermissions() {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            list += Manifest.permission.BLUETOOTH_SCAN
            list += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            list += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33) {
            list += Manifest.permission.POST_NOTIFICATIONS
        }
        permLauncher.launch(list.toTypedArray())
    }
}

// =============================================================================
//  Nothing OS × Liquid Glass UI Primitives
// =============================================================================
@Composable
private fun LiquidGlassBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize().background(BgDeep)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft monochrome glyph-light blooms + whisper of Nothing Red behind frosted glass
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x1DFFFFFF), Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.06f),
                    radius = size.width * 0.72f
                ),
                center = Offset(size.width * 0.14f, size.height * 0.06f),
                radius = size.width * 0.72f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x1CD71921), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.24f),
                    radius = size.width * 0.64f
                ),
                center = Offset(size.width * 0.92f, size.height * 0.24f),
                radius = size.width * 0.64f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x14FFFFFF), Color.Transparent),
                    center = Offset(size.width * 0.20f, size.height * 0.92f),
                    radius = size.width * 0.66f
                ),
                center = Offset(size.width * 0.20f, size.height * 0.92f),
                radius = size.width * 0.66f
            )

            // Signature Nothing OS dot-matrix background grid
            val step = 18.dp.toPx()
            val dotRadius = 0.85.dp.toPx()
            val dotColor = Color(0x17FFFFFF)
            var y = step / 2f
            while (y < size.height) {
                var x = step / 2f
                while (x < size.width) {
                    drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        content()
    }
}

@Composable
private fun NothingSectionHeader(
    title: String,
    trailing: String? = null,
    trailingColor: Color = TextMuted,
    showRedDot: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showRedDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(NothingRed)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = title.uppercase(Locale.US),
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing.uppercase(Locale.US),
                color = trailingColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp
            )
        }
    }
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    padding: Dp = 16.dp,
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (accentBorder != null) {
        Brush.verticalGradient(listOf(accentBorder.copy(alpha = 0.72f), accentBorder.copy(alpha = 0.18f)))
    } else {
        Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderBottom))
    }
    val fillBrush = Brush.verticalGradient(listOf(GlassSurfaceElevated, GlassSurface))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fillBrush)
            .border(1.dp, borderBrush, shape)
            .padding(padding),
        content = content
    )
}

@Composable
private fun GlassSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(Color(0x78000000))
            .border(1.dp, Color(0x28FFFFFF), shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val pillShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(pillShape)
                    .background(if (selected) NothingWhite else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.Black else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GlassSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NothingWhite,
                checkedTrackColor = NothingRed,
                uncheckedThumbColor = Color(0xFFA8ABB2),
                uncheckedTrackColor = Color(0x26FFFFFF),
                uncheckedBorderColor = Color(0x42FFFFFF)
            )
        )
    }
}

@Composable
private fun GlassActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    primary: Boolean = false,
    icon: ImageVector? = null
) {
    val shape = RoundedCornerShape(999.dp)
    if (primary || destructive) {
        val bg = if (destructive) NothingRed else NothingWhite
        val fg = if (destructive) Color.White else Color.Black
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = bg,
                contentColor = fg,
                disabledContainerColor = bg.copy(alpha = 0.24f),
                disabledContentColor = fg.copy(alpha = 0.45f)
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = modifier.heightIn(min = 48.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            border = BorderStroke(1.dp, if (enabled) Color(0x34FFFFFF) else Color(0x16FFFFFF)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0x14FFFFFF),
                contentColor = TextPrimary,
                disabledContainerColor = Color(0x08FFFFFF),
                disabledContentColor = TextMuted
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = modifier.heightIn(min = 48.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

// =============================================================================
//  Root App Shell + Floating Nothing Frosted Glass Dock
// =============================================================================
@Composable
private fun KeychainStudioApp(onRequestPermissions: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val connState by KeychainBleManager.connectionState.collectAsState()
    val kState by KeychainBleManager.keychainState.collectAsState()
    val bleError by KeychainBleManager.bleError.collectAsState()

    var selectedTab by remember { mutableStateOf(0) }
    var showPairDialog by remember { mutableStateOf(false) }

    var blePermOk by remember { mutableStateOf(hasBlePermissions(ctx)) }
    var notifAccessOk by remember { mutableStateOf(isNotificationAccessGranted(ctx)) }
    var batteryOk by remember { mutableStateOf(isBatteryOptimizationIgnored(ctx)) }

    // Refresh permissions instantly when returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                blePermOk = hasBlePermissions(ctx)
                notifAccessOk = isNotificationAccessGranted(ctx)
                batteryOk = isBatteryOptimizationIgnored(ctx)
                if (blePermOk) KeychainBleManager.autoReconnectIfSaved()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // Automatically exit canvas draw mode when switching away from Canvas tab
    LaunchedEffect(selectedTab, connState) {
        if (connState == ConnectionState.CONNECTED) {
            KeychainBleManager.sendCommand(if (selectedTab == 2) "M,1" else "M,0", reliable = true)
        }
    }

    val isConnected = connState == ConnectionState.CONNECTED

    LiquidGlassBackdrop {
        Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopBrandBar(
                    kState = kState,
                    connState = connState,
                    onOpenPair = {
                        if (!blePermOk) onRequestPermissions()
                        else showPairDialog = true
                    }
                )

                // Tab content (scrolls smoothly behind the floating frosted dock)
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        0 -> HomeTab(
                            kState = kState,
                            connState = connState,
                            bleError = bleError,
                            blePermOk = blePermOk,
                            notifAccessOk = notifAccessOk,
                            batteryOk = batteryOk,
                            onRequestPermissions = onRequestPermissions,
                            onOpenPair = { showPairDialog = true }
                        )
                        1 -> FacesTab(kState = kState, isConnected = isConnected)
                        2 -> CanvasTab(kState = kState, isConnected = isConnected)
                        3 -> AlertsTab(isConnected = isConnected, notifAccessOk = notifAccessOk)
                        4 -> ConfigTab(kState = kState, isConnected = isConnected, batteryOk = batteryOk)
                    }
                }
            }

            // Floating Nothing OS Smoked-Glass Bottom Dock
            FloatingGlassDock(
                selectedTab = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        if (showPairDialog) {
            PairingDialog(
                connState = connState,
                kState = kState,
                bleError = bleError,
                onDismiss = {
                    KeychainBleManager.stopScan()
                    showPairDialog = false
                }
            )
        }
    }
}

@Composable
private fun TopBrandBar(
    kState: KeychainState,
    connState: ConnectionState,
    onOpenPair: () -> Unit
) {
    val ctx = LocalContext.current
    val logoResId = remember {
        ctx.resources.getIdentifier("ic_launcher_logo", "drawable", ctx.packageName)
    }
    val isConnected = connState == ConnectionState.CONNECTED
    val pillLabel = when (connState) {
        ConnectionState.CONNECTED -> kState.deviceName.take(14)
        ConnectionState.PAIRING -> "ENTER PIN"
        ConnectionState.CONNECTING -> "LINKING"
        ConnectionState.SCANNING -> "SCANNING"
        ConnectionState.DISCONNECTED -> "CONNECT"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (logoResId != 0) {
                Image(
                    painter = painterResource(id = logoResId),
                    contentDescription = "sac.builds logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(1.dp, GlassBorderTop, CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x1EFFFFFF))
                        .border(1.dp, GlassBorderTop, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = NothingWhite, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "KEYCHAIN STUDIO",
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = "SAC.BUILDS // BLE",
                    color = TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 1.0.sp
                )
            }
        }

        val pillShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .heightIn(min = 42.dp)
                .clip(pillShape)
                .background(if (isConnected) AccentGreen.copy(alpha = 0.14f) else Color(0x1AFFFFFF))
                .border(
                    1.dp,
                    if (isConnected) AccentGreen.copy(alpha = 0.65f) else GlassBorderTop,
                    pillShape
                )
                .clickable { onOpenPair() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isConnected) AccentGreen else NothingRed)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = pillLabel.uppercase(Locale.US),
                color = if (isConnected) AccentGreen else TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FloatingGlassDock(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        "Home" to Icons.Rounded.Home,
        "Faces" to Icons.Rounded.Face,
        "Canvas" to Icons.Rounded.Brush,
        "Alerts" to Icons.Rounded.Notifications,
        "Config" to Icons.Rounded.Tune
    )
    val dockShape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(GlassDockBg)
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x45FFFFFF), Color(0x16FFFFFF))), dockShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { idx, (label, icon) ->
            val selected = idx == selectedTab
            val itemShape = RoundedCornerShape(999.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(itemShape)
                    .background(if (selected) NothingWhite else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) Color.Black else TextMuted,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    color = if (selected) Color.Black else TextMuted,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

// =============================================================================
//  TAB 0: HOME (Dual-OLED Preview, Setup Card, Lyrics, Quick Actions)
// =============================================================================
@Composable
private fun HomeTab(
    kState: KeychainState,
    connState: ConnectionState,
    bleError: String?,
    blePermOk: Boolean,
    notifAccessOk: Boolean,
    batteryOk: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenPair: () -> Unit
) {
    val ctx = LocalContext.current
    val isConnected = connState == ConnectionState.CONNECTED
    var lyricMode by remember { mutableStateOf(KeychainPrefs.getLyricMode(ctx)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Dual-OLED Hardware Preview
        DualOledPreviewCard(kState = kState, isConnected = isConnected)

        // 2. Disconnected Banner
        if (!isConnected) {
            GlassCard(accentBorder = NothingRed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = if (connState == ConnectionState.PAIRING) "ENTER PIN ON PHONE" else "KEYCHAIN OFFLINE",
                            color = TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = bleError ?: "Power on your keychain nearby to sync faces, live lyrics and alerts.",
                            color = if (bleError != null) NothingRed else TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                    GlassActionButton(
                        text = if (connState == ConnectionState.CONNECTING) "Linking" else "Connect",
                        primary = true,
                        onClick = {
                            if (!blePermOk) onRequestPermissions() else onOpenPair()
                        }
                    )
                }
            }
        }

        // 3. One-Time Setup Checklist (auto-hides on ON_RESUME once complete)
        if (!blePermOk || !notifAccessOk || !batteryOk) {
            GlassCard {
                NothingSectionHeader(title = "Quick setup")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Allow these once so live Spotify/YT Music lyrics and alerts keep running in your pocket.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                if (!blePermOk) {
                    GlassActionButton(
                        text = "1. Allow Bluetooth Access",
                        primary = true,
                        icon = Icons.Rounded.Bluetooth,
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (!notifAccessOk) {
                    GlassActionButton(
                        text = "2. Allow Music & Alerts Access",
                        primary = blePermOk,
                        icon = Icons.Rounded.Notifications,
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (!batteryOk) {
                    GlassActionButton(
                        text = "3. Keep Running in Background",
                        icon = Icons.Rounded.BatteryChargingFull,
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 4. Now Playing & Live Lyrics Card
        GlassCard {
            NothingSectionHeader(
                title = "Now playing",
                trailing = when {
                    !kState.musicPlaying -> "Idle"
                    kState.musicPaused -> "Paused"
                    kState.hasSynced -> "Synced"
                    kState.hasLyrics -> "Lyrics"
                    else -> "Playing"
                },
                trailingColor = if (kState.musicPlaying && !kState.musicPaused) NothingRed else TextMuted
            )

            Spacer(Modifier.height(10.dp))
            Text(
                text = kState.trackTitle,
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = kState.trackArtist,
                color = TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x99000000))
                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = kState.liveLyric,
                    color = NothingWhite,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(14.dp))
            Text("Hindi & non-English lyrics", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            GlassSegmentedControl(
                options = listOf("Translate EN", "Hinglish", "Original"),
                selectedIndex = lyricMode,
                onSelect = { mode ->
                    lyricMode = mode
                    KeychainPrefs.setLyricMode(ctx, mode)
                    KeychainCompanionService.repushCurrentTrackLyrics()
                }
            )

            Spacer(Modifier.height(14.dp))
            val secStr = String.format(Locale.US, "%+.1fs", kState.lyricOffsetDeciSec / 10f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Lyrics early / late", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(secStr, color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "-0.5s",
                    enabled = isConnected,
                    onClick = { KeychainBleManager.sendCommand("LO,-500") },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Reset",
                    enabled = isConnected,
                    onClick = { KeychainBleManager.sendCommand("LO,0") },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "+0.5s",
                    enabled = isConnected,
                    onClick = { KeychainBleManager.sendCommand("LO,500") },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))
            Text("Lyric animation", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            GlassSegmentedControl(
                options = listOf("Slide", "Type", "Wave"),
                selectedIndex = kState.lyricAnim % 3,
                enabled = isConnected,
                onSelect = { KeychainBleManager.sendCommand("LA,$it") }
            )
        }

        // 5. Quick Actions Card
        GlassCard {
            NothingSectionHeader(title = "Quick actions")
            Spacer(Modifier.height(12.dp))
            GlassActionButton(
                text = "Sync time & weather",
                primary = true,
                enabled = isConnected,
                icon = Icons.Rounded.Refresh,
                onClick = {
                    KeychainBleManager.syncTime()
                    KeychainCompanionService.triggerWeatherSync()
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "PEEK ON RIGHT OLED (5S)",
                color = TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                letterSpacing = 1.0.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "Clock",
                    enabled = isConnected,
                    icon = Icons.Rounded.Schedule,
                    onClick = { KeychainBleManager.sendCommand("PK,1") },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Weather",
                    enabled = isConnected,
                    icon = Icons.Rounded.WbSunny,
                    onClick = { KeychainBleManager.sendCommand("PK,2") },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "Lyrics",
                    enabled = isConnected,
                    icon = Icons.Rounded.MusicNote,
                    onClick = { KeychainBleManager.sendCommand("PK,3") },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Charge",
                    enabled = isConnected,
                    icon = Icons.Rounded.Bolt,
                    onClick = { KeychainBleManager.sendCommand("PK,5") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// =============================================================================
//  LIVE DUAL-OLED HARDWARE PREVIEW (Nothing Transparent Hardware Module)
// =============================================================================
@Composable
private fun DualOledPreviewCard(kState: KeychainState, isConnected: Boolean) {
    val canvasVersion by KeychainBleManager.canvasVersion.collectAsState()
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var animTick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(5000L)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(130L)
            animTick++
        }
    }

    val faceNameL = kState.faces.getOrElse(kState.faceL) { "Flame" }
    val faceNameR = kState.faces.getOrElse(kState.faceR) { faceNameL }

    GlassCard(padding = 14.dp) {
        NothingSectionHeader(
            title = "Dual OLED // Live",
            trailing = if (isConnected) "Online" else "Preview",
            trailingColor = if (isConnected) AccentGreen else TextMuted
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            SingleOledPanel(
                label = "L // ${KeychainProtocol.screenModeLabel(kState.modeL)}",
                mode = kState.modeL,
                faceName = faceNameL,
                mirrorFace = false,
                kState = kState,
                nowMs = nowMs,
                animTick = animTick,
                canvasVersion = canvasVersion,
                modifier = Modifier.weight(1f)
            )
            SingleOledPanel(
                label = "R // ${KeychainProtocol.screenModeLabel(kState.modeR)}",
                mode = kState.modeR,
                faceName = faceNameR,
                mirrorFace = kState.mirrorRight,
                kState = kState,
                nowMs = nowMs,
                animTick = animTick,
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
    nowMs: Long,
    animTick: Int,
    canvasVersion: Int,
    modifier: Modifier = Modifier
) {
    val effectiveMode = when {
        kState.drawMode && mode == 0 -> 6
        mode == 0 && kState.musicPlaying && !kState.musicPaused -> 2
        mode == 0 -> 1
        else -> mode
    }
    val shape = RoundedCornerShape(16.dp)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, Brush.verticalGradient(listOf(Color(0x4DFFFFFF), Color(0x1AFFFFFF))), shape),
            contentAlignment = Alignment.Center
        ) {
            when (effectiveMode) {
                1 -> {
                    FaceOledArtwork(
                        faceName = faceName,
                        inverted = kState.invFace,
                        mirrorHoriz = mirrorFace,
                        animTick = animTick,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                2 -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = kState.trackTitle,
                            color = TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = kState.liveLyric,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            maxLines = 3,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                3 -> {
                    val fmt = if (kState.use24) "HH:mm" else "h:mm a"
                    val timeStr = SimpleDateFormat(fmt, Locale.US).format(Date(nowMs))
                    Text(timeStr, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                4 -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(kState.city.uppercase(Locale.US), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("${kState.tempC.roundToInt()}\u00B0C", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    }
                }
                5 -> {
                    Text("BLE PAIR", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                6 -> {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ver = canvasVersion
                        val bg = if (kState.invDraw) Color.White else Color.Black
                        val fg = if (kState.invDraw) Color.Black else Color.White
                        drawRect(bg)
                        val pxW = size.width / 128f
                        val pxH = size.height / 64f
                        if (ver >= 0) {
                            for (y in 0 until 64) {
                                val row = y * 128
                                for (x in 0 until 128) {
                                    if (KeychainBleManager.canvasPixels[row + x]) {
                                        drawRect(fg, Offset(x * pxW, y * pxH), Size(pxW + 0.4f, pxH + 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }
                7 -> {
                    Text("OFF", color = Color(0xFF4A4D55), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }

            // Subtle smoked-glass reflection across top edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color(0x1BFFFFFF), Color.Transparent)))
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label.uppercase(Locale.US),
            color = TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// =============================================================================
//  REAL ANIMATED OLED SPRITE STRIPS + METEOR / VECTOR FALLBACK
// =============================================================================
@Composable
private fun FaceOledArtwork(
    faceName: String,
    inverted: Boolean = false,
    mirrorHoriz: Boolean = false,
    animTick: Int = 0,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val sprite = remember(faceName) { FaceBitmapCache.load(ctx, faceName) }
    val bg = if (inverted) Color.White else Color.Black
    val fg = if (inverted) Color.Black else Color.White

    if (sprite != null) {
        val frameIdx = if (sprite.frameCount > 1) (animTick % sprite.frameCount) else 0
        Canvas(
            modifier = modifier.graphicsLayer {
                scaleX = if (mirrorHoriz) -1f else 1f
            }
        ) {
            drawRect(bg)
            val pad = 3.dp.toPx()
            val availW = (size.width - pad * 2f).coerceAtLeast(1f)
            val availH = (size.height - pad * 2f).coerceAtLeast(1f)
            val aspect = sprite.sheet.width.toFloat() / sprite.frameH.toFloat()
            val drawW: Float
            val drawH: Float
            if (availW / availH > aspect) {
                drawH = availH
                drawW = drawH * aspect
            } else {
                drawW = availW
                drawH = drawW / aspect
            }
            val dstX = ((size.width - drawW) / 2f).roundToInt()
            val dstY = ((size.height - drawH) / 2f).roundToInt()
            drawImage(
                image = sprite.sheet,
                srcOffset = IntOffset(0, frameIdx * sprite.frameH),
                srcSize = IntSize(sprite.sheet.width, sprite.frameH),
                dstOffset = IntOffset(dstX, dstY),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                colorFilter = ColorFilter.tint(fg),
                filterQuality = FilterQuality.None
            )
        }
        return
    }

    // Procedural animated Meteor Shower (or crisp OLED eye fallback if headers weren't bundled)
    val glow = fg.copy(alpha = 0.25f)
    Canvas(
        modifier = modifier.graphicsLayer {
            scaleX = if (mirrorHoriz) -1f else 1f
        }
    ) {
        drawRect(bg)
        val w = size.width
        val h = size.height
        val strokeW = (h * 0.065f).coerceAtLeast(2f)

        if (faceName.lowercase(Locale.US) == "meteor") {
            val phase = (animTick % 18) / 18f
            val meteors = listOf(
                Triple(0.28f, 0.05f, 0.24f),
                Triple(0.64f, 0.38f, 0.30f),
                Triple(0.92f, 0.70f, 0.22f)
            )
            meteors.forEach { (startX, offset, len) ->
                val t = (phase + offset) % 1f
                val headX = w * (startX - t * 0.48f)
                val headY = h * (0.10f + t * 0.82f)
                val tailX = headX + w * len * 0.55f
                val tailY = headY - h * len * 0.95f
                val p0 = Offset(headX, headY)
                val p1 = Offset(tailX, tailY)
                drawLine(
                    brush = Brush.linearGradient(listOf(fg, fg.copy(alpha = 0.35f), Color.Transparent), p0, p1),
                    start = p0,
                    end = p1,
                    strokeWidth = strokeW * 0.95f,
                    cap = StrokeCap.Round
                )
                drawCircle(glow, h * 0.085f, p0)
                drawCircle(fg, h * 0.042f, p0)
            }
            listOf(0.18f to 0.24f, 0.56f to 0.22f, 0.32f to 0.56f, 0.82f to 0.74f).forEachIndexed { i, (sx, sy) ->
                val twinkle = if ((animTick + i * 3) % 6 < 4) 0.85f else 0.30f
                drawCircle(fg.copy(alpha = twinkle), h * 0.028f, Offset(w * sx, h * sy))
            }
        } else {
            val ew = w * 0.24f
            val eh = h * 0.44f
            val yTop = (h - eh) / 2f
            drawRoundRect(fg, Offset(w * 0.20f, yTop), Size(ew, eh), CornerRadius(ew * 0.42f))
            drawRoundRect(fg, Offset(w * 0.56f, yTop), Size(ew, eh), CornerRadius(ew * 0.42f))
        }
    }
}

// =============================================================================
//  TAB 1: FACES (Live Animated Real 128x64 OLED Pixel-Art Cards)
// =============================================================================
@Composable
private fun FacesTab(kState: KeychainState, isConnected: Boolean) {
    var targetIdx by remember { mutableStateOf(0) } // 0=Both, 1=Left, 2=Right
    var animTick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(130L)
            animTick++
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        GlassCard(padding = 14.dp) {
            NothingSectionHeader(title = "Eye animations", trailing = "${kState.faces.size} packs")
            Spacer(Modifier.height(10.dp))
            GlassSegmentedControl(
                options = listOf("Both", "Left", "Right"),
                selectedIndex = targetIdx,
                enabled = isConnected,
                onSelect = { idx ->
                    targetIdx = idx
                    if (idx != 0) KeychainBleManager.sendCommand("H,0")
                }
            )
            Spacer(Modifier.height(8.dp))
            GlassSwitchRow(
                title = "Auto shuffle",
                subtitle = "Cycle through animations automatically",
                checked = kState.shuffleOn,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("H,${if (it) 1 else 0}") }
            )
            GlassSwitchRow(
                title = "Invert OLED colours",
                checked = kState.invFace,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("IF,${if (it) 1 else 0}") }
            )
        }

        Spacer(Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 112.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(kState.faces) { idx, name ->
                val isSelected = when (targetIdx) {
                    1 -> idx == kState.faceL
                    2 -> idx == kState.faceR
                    else -> idx == kState.faceL && idx == kState.faceR
                }
                val badge = when {
                    idx == kState.faceL && idx == kState.faceR -> "L+R"
                    idx == kState.faceL -> "L"
                    idx == kState.faceR -> "R"
                    else -> ""
                }
                val cardShape = RoundedCornerShape(22.dp)
                Column(
                    modifier = Modifier
                        .alpha(if (isConnected) 1f else 0.55f)
                        .clip(cardShape)
                        .background(if (isSelected) Color(0x22FFFFFF) else GlassSurface)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) NothingWhite else Color(0x26FFFFFF),
                            shape = cardShape
                        )
                        .clickable(enabled = isConnected) {
                            KeychainBleManager.sendCommand("H,0")
                            when (targetIdx) {
                                1 -> KeychainBleManager.sendCommand("FL,$idx")
                                2 -> KeychainBleManager.sendCommand("FR,$idx")
                                else -> KeychainBleManager.sendCommand("FB,$idx")
                            }
                        }
                        .padding(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color.Black)
                            .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(13.dp))
                    ) {
                        FaceOledArtwork(
                            faceName = name,
                            inverted = kState.invFace,
                            animTick = animTick,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(18.dp)
                                .align(Alignment.TopCenter)
                                .background(Brush.verticalGradient(listOf(Color(0x1DFFFFFF), Color.Transparent)))
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = name.replace("_", " ").uppercase(Locale.US),
                            color = TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (badge.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(NothingRed)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = badge,
                                    color = NothingRed,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
//  TAB 2: CANVAS (Persistent 128x64 Pixel Pad, Throttled Live Draw, Undo, Stamp)
// =============================================================================
@Composable
private fun CanvasTab(kState: KeychainState, isConnected: Boolean) {
    val ctx = LocalContext.current
    val canvasVersion by KeychainBleManager.canvasVersion.collectAsState()
    val canUndo by KeychainBleManager.canUndoCanvas.collectAsState()

    var toolIdx by remember { mutableStateOf(0) } // 0=Brush, 1=Eraser
    var penSize by remember { mutableStateOf(2f) }
    var stampText by remember { mutableStateOf("") }
    var clearFirst by remember { mutableStateOf(KeychainPrefs.isClearBeforeStamp(ctx)) }
    var lastSendMs by remember { mutableStateOf(0L) }
    var prevPt by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard {
            NothingSectionHeader(title = "Pixel canvas", trailing = "128 \u00D7 64")
            Spacer(Modifier.height(10.dp))

            val padShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(padShape)
                    .background(Color.Black)
                    .border(1.5.dp, Color(0x4DFFFFFF), padShape)
                    .pointerInput(toolIdx, penSize, isConnected) {
                        detectTapGestures { offset ->
                            val x = ((offset.x / size.width) * 128f).toInt().coerceIn(0, 127)
                            val y = ((offset.y / size.height) * 64f).toInt().coerceIn(0, 63)
                            val erase = (toolIdx == 1)
                            val sz = penSize.roundToInt()
                            KeychainBleManager.saveCanvasUndoPoint()
                            KeychainBleManager.drawDotLocal(x, y, sz, erase)
                            if (isConnected) {
                                KeychainBleManager.sendCommand("${if (erase) "E" else "P"},$x,$y,$sz", reliable = false)
                            }
                        }
                    }
                    .pointerInput(toolIdx, penSize, isConnected) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val x = ((offset.x / size.width) * 128f).toInt().coerceIn(0, 127)
                                val y = ((offset.y / size.height) * 64f).toInt().coerceIn(0, 63)
                                prevPt = x to y
                                val erase = (toolIdx == 1)
                                val sz = penSize.roundToInt()
                                KeychainBleManager.saveCanvasUndoPoint()
                                KeychainBleManager.drawDotLocal(x, y, sz, erase)
                                if (isConnected) {
                                    KeychainBleManager.sendCommand("${if (erase) "E" else "P"},$x,$y,$sz", reliable = false)
                                }
                            },
                            onDragEnd = {
                                prevPt = null
                                if (isConnected) KeychainBleManager.pushFullCanvasFrame()
                            },
                            onDragCancel = {
                                prevPt = null
                                if (isConnected) KeychainBleManager.pushFullCanvasFrame()
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val x = ((change.position.x / size.width) * 128f).toInt().coerceIn(0, 127)
                                val y = ((change.position.y / size.height) * 64f).toInt().coerceIn(0, 63)
                                val (lx, ly) = prevPt ?: (x to y)
                                if (x == lx && y == ly) return@detectDragGestures
                                val erase = (toolIdx == 1)
                                val sz = penSize.roundToInt()
                                KeychainBleManager.drawLineLocal(lx, ly, x, y, sz, erase)
                                val now = System.currentTimeMillis()
                                if (isConnected && now - lastSendMs >= 22L) {
                                    lastSendMs = now
                                    KeychainBleManager.sendCommand(
                                        "${if (erase) "EL" else "L"},$lx,$ly,$x,$y,$sz",
                                        reliable = false
                                    )
                                }
                                prevPt = x to y
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val ver = canvasVersion
                    val bg = if (kState.invDraw) Color.White else Color.Black
                    val fg = if (kState.invDraw) Color.Black else Color.White
                    drawRect(bg)
                    val pxW = size.width / 128f
                    val pxH = size.height / 64f
                    if (ver >= 0) {
                        for (y in 0 until 64) {
                            val row = y * 128
                            for (x in 0 until 128) {
                                if (KeychainBleManager.canvasPixels[row + x]) {
                                    drawRect(fg, Offset(x * pxW, y * pxH), Size(pxW + 0.5f, pxH + 0.5f))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassSegmentedControl(
                options = listOf("Brush", "Eraser"),
                selectedIndex = toolIdx,
                onSelect = { toolIdx = it }
            )

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Brush size", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = penSize,
                    onValueChange = { penSize = it },
                    valueRange = 1f..7f,
                    steps = 5,
                    colors = SliderDefaults.colors(
                        thumbColor = NothingWhite,
                        activeTrackColor = NothingRed,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${penSize.roundToInt()} PX", color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = if (kState.invDraw) "Inverted" else "Invert",
                    enabled = isConnected,
                    onClick = { KeychainBleManager.sendCommand("ID,${if (kState.invDraw) 0 else 1}") },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Undo",
                    enabled = canUndo,
                    icon = Icons.Rounded.Undo,
                    onClick = { KeychainBleManager.undoCanvas() },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Clear",
                    destructive = true,
                    icon = Icons.Rounded.Delete,
                    onClick = { KeychainBleManager.clearLocalCanvas(saveUndo = true) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Text Stamp Card
        GlassCard {
            NothingSectionHeader(title = "Stamp text")
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = stampText,
                onValueChange = { stampText = it.take(28) },
                placeholder = { Text("Type a short note or name...", color = TextMuted, fontSize = 14.sp) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NothingWhite,
                    unfocusedBorderColor = Color(0x30FFFFFF),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = NothingRed
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            GlassSwitchRow(
                title = "Clear canvas before stamping",
                subtitle = "Prevents new text from overlapping old drawings",
                checked = clearFirst,
                onCheckedChange = {
                    clearFirst = it
                    KeychainPrefs.setClearBeforeStamp(ctx, it)
                }
            )
            Spacer(Modifier.height(8.dp))
            GlassActionButton(
                text = "Stamp & Push to OLED",
                primary = true,
                enabled = stampText.isNotBlank(),
                onClick = {
                    KeychainBleManager.saveCanvasUndoPoint()
                    stampTextOntoCanvas(stampText.trim(), clearFirst)
                    if (isConnected) KeychainBleManager.pushFullCanvasFrame()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun stampTextOntoCanvas(text: String, clearFirst: Boolean) {
    val bmp = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.drawColor(android.graphics.Color.BLACK)
    if (!clearFirst) {
        val pxPaint = Paint().apply { color = android.graphics.Color.WHITE }
        for (y in 0 until 64) {
            for (x in 0 until 128) {
                if (KeychainBleManager.canvasPixels[y * 128 + x]) c.drawPoint(x.toFloat(), y.toFloat(), pxPaint)
            }
        }
    }
    val paint = Paint().apply {
        color = android.graphics.Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        isAntiAlias = false
    }
    var sz = 24f
    paint.textSize = sz
    while (sz > 9f && paint.measureText(text) > 120f) {
        sz -= 1f
        paint.textSize = sz
    }
    val fm = paint.fontMetrics
    val baseline = 32f - (fm.ascent + fm.descent) / 2f
    c.drawText(text, 64f, baseline, paint)

    for (y in 0 until 64) {
        for (x in 0 until 128) {
            val pixel = bmp.getPixel(x, y)
            val luma = android.graphics.Color.red(pixel)
            KeychainBleManager.canvasPixels[y * 128 + x] = luma > 100
        }
    }
    bmp.recycle()
    KeychainBleManager.drawDotLocal(0, 0, 0, erase = !KeychainBleManager.canvasPixels[0])
}

// =============================================================================
//  TAB 3: ALERTS (OTP Privacy Guard + Searchable All-Installed-Apps Picker)
// =============================================================================
@Composable
private fun AlertsTab(isConnected: Boolean, notifAccessOk: Boolean) {
    val ctx = LocalContext.current
    var otpGuard by remember { mutableStateOf(KeychainPrefs.isOtpGuardEnabled(ctx)) }
    var quietUnlocked by remember { mutableStateOf(KeychainPrefs.isQuietWhenUnlocked(ctx)) }
    var allowedApps by remember { mutableStateOf(KeychainPrefs.getAllowedApps(ctx)) }
    var searchQuery by remember { mutableStateOf("") }
    var allApps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }

    LaunchedEffect(Unit) {
        allApps = withContext(Dispatchers.IO) { loadInstalledApps(ctx) }
    }

    val filtered = remember(allApps, searchQuery, allowedApps) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val list = if (q.isEmpty()) allApps else allApps.filter {
            it.label.lowercase(Locale.US).contains(q) || it.pkg.lowercase(Locale.US).contains(q)
        }
        list.sortedWith(compareByDescending<AppEntry> { it.pkg in allowedApps }.thenBy { it.label.lowercase(Locale.US) })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        GlassCard(padding = 14.dp) {
            NothingSectionHeader(title = "Privacy & alerts", trailing = "${allowedApps.size} active")
            Spacer(Modifier.height(8.dp))
            GlassSwitchRow(
                title = "Block OTPs & banking alerts",
                subtitle = "Hides verification codes, UPI PINs and bank alerts from OLED",
                checked = otpGuard,
                onCheckedChange = {
                    otpGuard = it
                    KeychainPrefs.setOtpGuardEnabled(ctx, it)
                }
            )
            GlassSwitchRow(
                title = "Quiet while phone is unlocked",
                subtitle = "Skip mirroring alerts when you are already using your phone",
                checked = quietUnlocked,
                onCheckedChange = {
                    quietUnlocked = it
                    KeychainPrefs.setQuietWhenUnlocked(ctx, it)
                }
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "Send test alert",
                    primary = true,
                    enabled = isConnected,
                    onClick = {
                        KeychainBleManager.pushNotification(
                            app = "KEYCHAIN",
                            title = "Alerts Ready",
                            msg = "Notifications are encrypted & working!",
                            sec = 10
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Dismiss",
                    enabled = isConnected,
                    onClick = { KeychainBleManager.dismissNotification() },
                    modifier = Modifier.weight(0.75f)
                )
            }
        }

        if (!notifAccessOk) {
            Spacer(Modifier.height(10.dp))
            GlassCard(accentBorder = NothingRed, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Notification access is off", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    GlassActionButton(
                        text = "Enable",
                        primary = true,
                        onClick = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search any installed app...", color = TextMuted, fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = TextMuted,
                        modifier = Modifier.clickable { searchQuery = "" }
                    )
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NothingWhite,
                unfocusedBorderColor = Color(0x30FFFFFF),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = GlassSurface,
                unfocusedContainerColor = GlassSurface,
                cursorColor = NothingRed
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 112.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.pkg }) { app ->
                val checked = app.pkg in allowedApps
                val rowShape = RoundedCornerShape(20.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .background(if (checked) Color(0x1DFFFFFF) else GlassSurface)
                        .border(1.dp, if (checked) Color(0x45FFFFFF) else Color(0x1CFFFFFF), rowShape)
                        .clickable {
                            val next = !checked
                            KeychainPrefs.setAppAllowed(ctx, app.pkg, next)
                            allowedApps = KeychainPrefs.getAllowedApps(ctx)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(app.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(app.pkg, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Switch(
                        checked = checked,
                        onCheckedChange = { next ->
                            KeychainPrefs.setAppAllowed(ctx, app.pkg, next)
                            allowedApps = KeychainPrefs.getAllowedApps(ctx)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NothingWhite,
                            checkedTrackColor = NothingRed,
                            uncheckedThumbColor = Color(0xFFA8ABB2),
                            uncheckedTrackColor = Color(0x26FFFFFF),
                            uncheckedBorderColor = Color(0x42FFFFFF)
                        )
                    )
                }
            }
        }
    }
}

// =============================================================================
//  TAB 4: CONFIG (Display Modes, Clock/Weather, Tools, Power, Advanced Log)
// =============================================================================
@Composable
private fun ConfigTab(kState: KeychainState, isConnected: Boolean, batteryOk: Boolean) {
    val ctx = LocalContext.current
    val logLine by KeychainBleManager.lastLog.collectAsState()

    var briDraft by remember(kState.brightness) { mutableStateOf(kState.brightness.toFloat()) }
    var scrollDraft by remember(kState.scrollSpd) { mutableStateOf(kState.scrollSpd.toFloat()) }
    var cityText by remember { mutableStateOf(KeychainPrefs.getWeatherCity(ctx)) }
    var idleDraft by remember(kState.idleOffMin) { mutableStateOf(kState.idleOffMin.toFloat()) }
    var showAdvanced by remember { mutableStateOf(false) }
    var confirmSleep by remember { mutableStateOf(false) }

    val screenModes = listOf(0 to "Auto", 1 to "Face", 2 to "Lyrics", 3 to "Clock", 4 to "Weather", 6 to "Canvas", 7 to "Off")

    fun sendConfigPatch(
        use24: Boolean = kState.use24,
        nightFrom: Int = kState.nightFrom,
        nightTo: Int = kState.nightTo,
        scrollSpd: Int = kState.scrollSpd,
        city: String = cityText.ifBlank { kState.city }
    ) {
        val cleanCity = KeychainProtocol.toOledAscii(city, "BLR").take(20)
        KeychainBleManager.sendCommand(
            "CF,${kState.tzMin},${if (use24) 1 else 0},$nightFrom,$nightTo,$scrollSpd|$cleanCity"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Dual OLED Display Settings
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    NothingSectionHeader(title = "Dual OLED display")
                }
                GlassActionButton(
                    text = "Swap",
                    enabled = isConnected,
                    icon = Icons.Rounded.SwapHoriz,
                    onClick = { KeychainBleManager.sendCommand("SWP") }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("Left OLED screen", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ModeChipRow(
                modes = screenModes,
                selected = kState.modeL,
                enabled = isConnected,
                onSelect = { KeychainBleManager.sendCommand("ML,$it") }
            )
            Spacer(Modifier.height(10.dp))
            Text("Right OLED screen", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ModeChipRow(
                modes = screenModes,
                selected = kState.modeR,
                enabled = isConnected,
                onSelect = { KeychainBleManager.sendCommand("MR,$it") }
            )

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Brightness", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = briDraft,
                    onValueChange = { briDraft = it },
                    onValueChangeFinished = {
                        if (isConnected) KeychainBleManager.sendCommand("BR,${briDraft.roundToInt()}")
                    },
                    valueRange = 1f..255f,
                    enabled = isConnected,
                    colors = SliderDefaults.colors(
                        thumbColor = NothingWhite,
                        activeTrackColor = NothingRed,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${(briDraft / 2.55f).roundToInt()}%", color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            GlassSwitchRow(
                title = "Mirror right eye",
                subtitle = "Flips the right animation horizontally for symmetric eyes",
                checked = kState.mirrorRight,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("MF,${if (it) 1 else 0}") }
            )
            GlassSwitchRow(
                title = "OLED burn-in pixel shift",
                checked = kState.burnShift,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("BS,${if (it) 1 else 0}") }
            )
        }

        // 2. Clock, Weather & Night Dim
        GlassCard {
            NothingSectionHeader(title = "Clock & weather")
            Spacer(Modifier.height(8.dp))
            GlassSwitchRow(
                title = "24-hour clock",
                checked = kState.use24,
                enabled = isConnected,
                onCheckedChange = { sendConfigPatch(use24 = it) }
            )
            GlassSwitchRow(
                title = "Auto night dim",
                subtitle = "Dims OLEDs between ${"%02d".format(kState.nightFrom)}:00 and ${"%02d".format(kState.nightTo)}:00",
                checked = kState.nightDim,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("ND,${if (it) 1 else 0}") }
            )
            if (kState.nightDim) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    GlassActionButton(
                        text = "Start: ${"%02d".format(kState.nightFrom)}:00",
                        enabled = isConnected,
                        onClick = { sendConfigPatch(nightFrom = (kState.nightFrom + 1) % 24) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassActionButton(
                        text = "End: ${"%02d".format(kState.nightTo)}:00",
                        enabled = isConnected,
                        onClick = { sendConfigPatch(nightTo = (kState.nightTo + 1) % 24) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Text scroll speed", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = scrollDraft,
                    onValueChange = { scrollDraft = it },
                    onValueChangeFinished = {
                        if (isConnected) sendConfigPatch(scrollSpd = scrollDraft.roundToInt())
                    },
                    valueRange = 10f..60f,
                    enabled = isConnected,
                    colors = SliderDefaults.colors(
                        thumbColor = NothingWhite,
                        activeTrackColor = NothingRed,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${scrollDraft.roundToInt()}", color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(8.dp))
            Text("Weather city", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = cityText,
                    onValueChange = { cityText = it.take(24) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NothingWhite,
                        unfocusedBorderColor = Color(0x30FFFFFF),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = NothingRed
                    ),
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Save",
                    primary = true,
                    onClick = {
                        KeychainPrefs.setWeatherCity(ctx, cityText)
                        if (isConnected) {
                            sendConfigPatch(city = cityText)
                            KeychainCompanionService.triggerWeatherSync()
                        }
                    }
                )
            }
        }

        // 3. Tools: Timer & Stopwatch
        GlassCard {
            NothingSectionHeader(title = "Tools")
            Spacer(Modifier.height(10.dp))

            val tmSec = ((kState.tmLeftMs + 999L) / 1000L).coerceAtLeast(0L)
            val tmFormatted = "%02d:%02d".format(tmSec / 60, tmSec % 60)
            val hasActiveTimer = kState.tmRun || kState.tmAlarm || (kState.tmLeftMs in 1 until kState.tmDurMs)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Countdown timer", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = if (kState.tmAlarm) "DONE" else tmFormatted,
                    color = if (kState.tmAlarm) NothingRed else TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("30s" to 30, "1m" to 60, "5m" to 300, "25m" to 1500).forEach { (lbl, secs) ->
                    GlassActionButton(
                        text = lbl,
                        enabled = isConnected,
                        onClick = { KeychainBleManager.sendCommand("TM,S,$secs") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (hasActiveTimer) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!kState.tmAlarm) {
                        GlassActionButton(
                            text = if (kState.tmRun) "Pause ($tmFormatted)" else "Resume ($tmFormatted)",
                            primary = true,
                            enabled = isConnected,
                            icon = if (kState.tmRun) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            onClick = { KeychainBleManager.sendCommand("TM,T") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    GlassActionButton(
                        text = if (kState.tmAlarm) "Stop alarm" else "Reset",
                        destructive = true,
                        enabled = isConnected,
                        onClick = { KeychainBleManager.sendCommand("TM,R") },
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color(0x1EFFFFFF))
            Spacer(Modifier.height(12.dp))

            val swSec = kState.swMs / 1000L
            val swStr = "%02d:%02d.%d".format(swSec / 60, swSec % 60, (kState.swMs / 100L) % 10L)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stopwatch", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(swStr, color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = if (kState.swRun) "Pause" else "Start",
                    primary = true,
                    enabled = isConnected,
                    icon = if (kState.swRun) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    onClick = { KeychainBleManager.sendCommand("SW,T") },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Reset",
                    enabled = isConnected && (kState.swMs > 0L || kState.swRun),
                    onClick = { KeychainBleManager.sendCommand("SW,R") },
                    modifier = Modifier.weight(0.75f)
                )
            }
        }

        // 4. Power & Background Reliability
        GlassCard {
            NothingSectionHeader(title = "Power & battery")
            Spacer(Modifier.height(8.dp))
            GlassSwitchRow(
                title = "Eco mode",
                subtitle = "Caps OLED brightness and frame rate for longer battery life",
                checked = kState.ecoMode,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("EC,${if (it) 1 else 0}") }
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Idle sleep", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = idleDraft,
                    onValueChange = { idleDraft = it },
                    onValueChangeFinished = {
                        if (isConnected) KeychainBleManager.sendCommand("IO,${idleDraft.roundToInt()}")
                    },
                    valueRange = 0f..60f,
                    enabled = isConnected,
                    colors = SliderDefaults.colors(
                        thumbColor = NothingWhite,
                        activeTrackColor = NothingRed,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (idleDraft.roundToInt() == 0) "NEVER" else "${idleDraft.roundToInt()}M",
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (!batteryOk) {
                Spacer(Modifier.height(6.dp))
                GlassActionButton(
                    text = "Allow unrestricted background usage",
                    icon = Icons.Rounded.BatteryChargingFull,
                    onClick = { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(8.dp))
            GlassActionButton(
                text = "Put keychain to deep sleep",
                destructive = true,
                enabled = isConnected,
                onClick = { confirmSleep = true },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 5. Collapsible Advanced Diagnostics Card
        GlassCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NothingSectionHeader(title = "Advanced", showRedDot = false)
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TextMuted
                )
            }
            AnimatedVisibility(visible = showAdvanced) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text("Latest event: $logLine", color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("APP VERSION 1.4.2 // NOTHING GLASS", color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }
    }

    if (confirmSleep) {
        AlertDialog(
            onDismissRequest = { confirmSleep = false },
            containerColor = Color(0xFF0E0F12),
            title = { Text("Put keychain to sleep?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Both OLEDs and Bluetooth will turn off until you press button D2 on the keychain.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSleep = false
                    KeychainBleManager.sendCommand("ZZ")
                }) { Text("SLEEP", color = NothingRed, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSleep = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun ModeChipRow(
    modes: List<Pair<Int, String>>,
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        modes.chunked(4).forEach { rowModes ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                rowModes.forEach { (id, lbl) ->
                    val active = id == selected
                    val shape = RoundedCornerShape(999.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .alpha(if (enabled) 1f else 0.45f)
                            .clip(shape)
                            .background(if (active) NothingWhite else Color(0x14FFFFFF))
                            .border(1.dp, if (active) NothingWhite else Color(0x28FFFFFF), shape)
                            .clickable(enabled = enabled) { onSelect(id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            color = if (active) Color.Black else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
//  STREAMLINED PAIRING DIALOG (Auto-Closes on Connect, Numbered PIN Steps, Forget)
// =============================================================================
@Composable
private fun PairingDialog(
    connState: ConnectionState,
    kState: KeychainState,
    bleError: String?,
    onDismiss: () -> Unit
) {
    val devices by KeychainBleManager.scannedDevices.collectAsState()
    var confirmForget by remember { mutableStateOf(false) }
    var wasInitiallyConnected by remember { mutableStateOf(connState == ConnectionState.CONNECTED) }

    LaunchedEffect(connState) {
        if (connState == ConnectionState.CONNECTED && !wasInitiallyConnected) {
            delay(350L)
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        if (connState == ConnectionState.DISCONNECTED) {
            KeychainBleManager.startScan()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E0F12),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (connState == ConnectionState.CONNECTED) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = if (connState == ConnectionState.CONNECTED) AccentGreen else NothingRed
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (connState == ConnectionState.CONNECTED) kState.deviceName.uppercase(Locale.US) else "PAIR KEYCHAIN",
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (connState == ConnectionState.CONNECTED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Encrypted Bluetooth connection active", color = AccentGreen, fontSize = 13.sp)
                    }
                    GlassActionButton(
                        text = "Disconnect",
                        onClick = {
                            KeychainBleManager.disconnect(forget = false)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    GlassActionButton(
                        text = "Forget keychain",
                        destructive = true,
                        onClick = { confirmForget = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "1. Power on your keychain nearby.\n2. Tap your keychain below.\n3. Enter the 6-digit PIN shown on its OLED.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    if (bleError != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = NothingRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(bleError, color = NothingRed, fontSize = 12.sp)
                        }
                    }
                    if (connState == ConnectionState.PAIRING) {
                        Text(
                            "WAITING FOR 6-DIGIT PIN...",
                            color = NothingRed,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (devices.isEmpty()) {
                        Text(
                            text = if (connState == ConnectionState.SCANNING) "Searching for nearby keychains..." else "No keychains found nearby.",
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    } else {
                        devices.forEach { dev ->
                            val sigLabel = when {
                                dev.rssi >= -65 -> "STRONG SIGNAL"
                                dev.rssi >= -80 -> "GOOD SIGNAL"
                                else -> "NEARBY"
                            }
                            val itemShape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(itemShape)
                                    .background(Color(0x18FFFFFF))
                                    .border(1.dp, Color(0x30FFFFFF), itemShape)
                                    .clickable {
                                        wasInitiallyConnected = false
                                        KeychainBleManager.connect(dev.address, dev.name)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(dev.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text(sigLabel, color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                                }
                                Text("PAIR", color = NothingRed, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (connState != ConnectionState.CONNECTED) {
                TextButton(onClick = { KeychainBleManager.startScan() }) {
                    Text("SCAN AGAIN", color = NothingWhite, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
        }
    )

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            containerColor = Color(0xFF0E0F12),
            title = { Text("Forget this keychain?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("This clears the encrypted bond on both your phone and keychain. You will enter a new 6-digit PIN next time.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    KeychainBleManager.disconnect(forget = true)
                    onDismiss()
                }) { Text("FORGET", color = NothingRed, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}
