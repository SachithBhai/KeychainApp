package com.sacbuilds.keychain

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessAlarm
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// =============================================================================
//  Calm Pastel Liquid Glass Design Tokens
// =============================================================================
private val BgDeep = Color(0xFF000000)
private val GlassSurface = Color(0xFF141416)
private val GlassBorderTop = Color(0x36FFFFFF)
private val GlassBorderBottom = Color(0x12FFFFFF)
private val AccentWhite = Color(0xFFF4F6FB)
private var AccentPastel by mutableStateOf(Color(0xFFE8323A)) // red by default

// Hue = angle, strength = distance from the centre. Brightness is capped so white text stays readable.
@Composable
private fun AccentWheel(onPick: (Color) -> Unit) {
    fun pick(x: Float, y: Float, size: Float) {
        val r = size / 2f
        val hue = (Math.toDegrees(kotlin.math.atan2((y - r).toDouble(), (x - r).toDouble())).toFloat() + 360f) % 360f
        val sat = (kotlin.math.hypot(x - r, y - r) / r).coerceIn(0.25f, 1f)
        onPick(Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, 0.85f))))
    }
    androidx.compose.foundation.Canvas(
        modifier = Modifier
            .size(200.dp)
            .pointerInput(Unit) {
                detectTapGestures { pick(it.x, it.y, size.width.toFloat()) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    pick(change.position.x, change.position.y, size.width.toFloat())
                }
            }
    ) {
        val hues = (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f % 360f, 1f, 0.85f))) }
        drawCircle(androidx.compose.ui.graphics.Brush.sweepGradient(hues))
        drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFFD9D9D9), Color.Transparent)))
    }
}

private val AccentChoices = listOf(
    "Red" to 0xFFE8323AL, "Orange" to 0xFFD95B00L, "Green" to 0xFF1B8A4BL,
    "Blue" to 0xFF2563EBL, "Purple" to 0xFF7C3AEDL, "Pink" to 0xFFD6336CL
)
private val AccentConnected = Color(0xFF8BE2B0)   // Calm pastel mint
private val AccentDestructive = Color(0xFFFFFFFF) // Soft pastel rose
private val TextPrimary = Color(0xFFF4F6FB)
private val TextSecondary = Color(0xFFC4C4C4)
private val TextMuted = Color(0xFF8A8A8A)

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
        AccentPastel = Color(getSharedPreferences("ui_theme", MODE_PRIVATE).getLong("accent", 0xFFE8323AL))
        enableEdgeToEdge()
        KeychainBleManager.init(this)
        if (hasBlePermissions(this)) {
            KeychainBleManager.autoReconnectIfSaved()
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentPastel,
                    background = BgDeep,
                    surface = Color(0xFF141416),
                    onPrimary = Color(0xFFFFFFFF),
                    onBackground = TextPrimary,
                    onSurface = TextPrimary
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDeep) {
                    KeychainStudioApp(onRequestPermissions = { requestAppPermissions() })
                }
            }
        }
    }

    private fun requestAppPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            needed.add(Manifest.permission.BLUETOOTH_SCAN)
            needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permLauncher.launch(needed.toTypedArray())
    }
}

private fun hasBlePermissions(ctx: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= 31) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}

private fun isNotificationAccessGranted(ctx: Context): Boolean {
    val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
    val cn = ComponentName(ctx, KeychainCompanionService::class.java).flattenToString()
    return flat.split(":").any { it.equals(cn, ignoreCase = true) }
}

private fun isBatteryOptimizationIgnored(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

private fun openBatteryOptimizationSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }
}

// =============================================================================
//  Root App Shell (Living Pastel Backdrop + Global Ringing Banner + 6-Tab Dock)
// =============================================================================
@Composable
private fun KeychainStudioApp(onRequestPermissions: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycleOwner = ctx as? LifecycleOwner

    val connState by KeychainBleManager.connectionState.collectAsState()
    val kState by KeychainBleManager.keychainState.collectAsState()
    val bleError by KeychainBleManager.bleError.collectAsState()
    val isRinging by PhoneAlarmPlayer.isRinging.collectAsState()
    val ringingReason by PhoneAlarmPlayer.activeReason.collectAsState()

    var selectedTab by remember { mutableStateOf(0) }
    var showPairDialog by remember { mutableStateOf(false) }

    var blePermOk by remember { mutableStateOf(hasBlePermissions(ctx)) }
    var notifAccessOk by remember { mutableStateOf(isNotificationAccessGranted(ctx)) }
    var batteryOk by remember { mutableStateOf(isBatteryOptimizationIgnored(ctx)) }

    // Backup foreground alarm checker (works even before Notification Service is enabled)
    LaunchedEffect(Unit) {
        while (true) {
            PhoneAlarmPlayer.checkScheduledAlarms(ctx)
            delay(1000L)
        }
    }

    // Refresh permission checklist immediately when returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                blePermOk = hasBlePermissions(ctx)
                notifAccessOk = isNotificationAccessGranted(ctx)
                batteryOk = isBatteryOptimizationIgnored(ctx)
                if (blePermOk) KeychainBleManager.autoReconnectIfSaved()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    // Enter/exit live OLED draw mode automatically when switching to/from Canvas tab
    LaunchedEffect(selectedTab, connState) {
        if (connState == ConnectionState.CONNECTED) {
            KeychainBleManager.sendCommand("M,${if (selectedTab == 2) 1 else 0}")
        }
    }

    val isConnected = connState == ConnectionState.CONNECTED

    Box(modifier = Modifier.fillMaxSize().background(BgDeep)) {
        LiquidGlassBackdrop()

        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            TopBrandBar(
                kState = kState,
                connState = connState,
                onOpenPair = {
                    if (!blePermOk) onRequestPermissions()
                    else showPairDialog = true
                }
            )

            // Global 1-tap Stop Alarm / Timer Ringing banner (visible from any tab)
            AnimatedVisibility(visible = isRinging) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AccentDestructive.copy(alpha = 0.22f))
                        .border(1.dp, AccentDestructive.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = AccentDestructive, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = ringingReason ?: "Alarm ringing",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassActionButton(
                        text = "Stop",
                        destructive = true,
                        icon = Icons.Rounded.VolumeOff,
                        onClick = {
                            PhoneAlarmPlayer.stopRinging()
                            if (kState.tmAlarm) KeychainBleManager.sendCommand("TM,R")
                            KeychainBleManager.dismissNotification()
                        }
                    )
                }
            }

            // Fluid directional spring transitions between tabs
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                        initialOffsetX = { fullWidth -> dir * (fullWidth / 4) }
                    ) + fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(170),
                                targetOffsetX = { fullWidth -> -dir * (fullWidth / 6) }
                            ) + fadeOut(tween(150))
                        )
                },
                label = "tabTransition",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { tab ->
                when (tab) {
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
                    3 -> TimeTab(kState = kState, isConnected = isConnected)
                    4 -> AlertsTab(isConnected = isConnected, notifAccessOk = notifAccessOk)
                    else -> ConfigTab(kState = kState, isConnected = isConnected, batteryOk = batteryOk)
                }
            }
        }

        FloatingGlassDock(
            selectedTab = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        )
    }

    if (showPairDialog) {
        PairSheetDialog(
            connState = connState,
            bleError = bleError,
            onDismiss = {
                KeychainBleManager.stopScan()
                showPairDialog = false
            }
        )
    }
}

// =============================================================================
//  Living Calm Pastel Ambient Backdrop (Zero Stray Dots or Lines)
// =============================================================================
@Composable
private fun LiquidGlassBackdrop() {
    val inf = rememberInfiniteTransition(label = "ambientBackdrop")
    val p1 by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orb1"
    )
    val p2 by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(32_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orb2"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        val c1 = Offset(w * (0.18f + 0.14f * cos(p1)), h * (0.12f + 0.08f * sin(p1)))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(AccentPastel.copy(alpha = 0.22f), Color.Transparent),
                center = c1,
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = c1
        )

        val c2 = Offset(w * (0.84f + 0.12f * sin(p2)), h * (0.44f + 0.10f * cos(p2)))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(AccentPastel.copy(alpha = 0.14f), Color.Transparent),
                center = c2,
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = c2
        )

        val c3 = Offset(w * (0.35f + 0.18f * cos(p2 * 0.7f)), h * (0.88f + 0.06f * sin(p1)))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(AccentPastel.copy(alpha = 0.12f), Color.Transparent),
                center = c3,
                radius = w * 0.68f
            ),
            radius = w * 0.68f,
            center = c3
        )
    }
}

// =============================================================================
//  Top Brand Bar (Aligned sac.builds Logo + Clean Text Status Pill, No Dot)
// =============================================================================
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
    val connected = connState == ConnectionState.CONNECTED
    val statusText = when (connState) {
        ConnectionState.CONNECTED -> kState.deviceName
        ConnectionState.CONNECTING -> "Connecting"
        ConnectionState.PAIRING -> "Enter PIN"
        ConnectionState.SCANNING -> "Scanning"
        ConnectionState.DISCONNECTED -> "Connect"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (logoResId != 0) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF6F6F2))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = logoResId),
                        contentDescription = "sac.builds logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassSurface)
                        .border(1.dp, GlassBorderTop, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = AccentPastel, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Keychain Studio",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (connected && kState.tempC != null) {
                        "${kState.city} · ${kState.tempC.roundToInt()}\u00B0C"
                    } else {
                        "sac.builds companion"
                    },
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        val pillShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clip(pillShape)
                .background(if (connected) AccentConnected.copy(alpha = 0.14f) else GlassSurface)
                .border(
                    1.dp,
                    if (connected) AccentConnected.copy(alpha = 0.45f) else GlassBorderTop,
                    pillShape
                )
                .clickable { onOpenPair() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (connected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                contentDescription = null,
                tint = if (connected) AccentConnected else AccentPastel,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = statusText,
                color = if (connected) AccentConnected else TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

// =============================================================================
//  Reusable Liquid Glass Primitives (Minimalist & High-Contrast)
// =============================================================================
@Composable
private fun GlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x1CFFFFFF), Color(0x0EFFFFFF))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderBottom)),
                shape = shape
            )
            .padding(padding),
        content = content
    )
}

@Composable
private fun SectionHeader(
    title: String,
    trailing: String? = null,
    trailingColor: Color = TextMuted
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                color = trailingColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun GlassActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "btnScale"
    )
    val shape = RoundedCornerShape(999.dp)
    val bg = when {
        destructive -> AccentDestructive.copy(alpha = 0.18f)
        primary -> AccentPastel
        else -> Color(0x18FFFFFF)
    }
    val border = when {
        destructive -> AccentDestructive.copy(alpha = 0.55f)
        primary -> AccentPastel
        else -> Color(0x2AFFFFFF)
    }
    val fg = when {
        destructive -> AccentDestructive
        primary -> Color(0xFFFFFFFF)
        else -> TextPrimary
    }

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GlassSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(999.dp)
    val animatedIdx by animateFloatAsState(
        targetValue = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)).toFloat(),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "segPill"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x26FFFFFF), shape)
            .padding(4.dp)
    ) {
        val segW = maxWidth / options.size.coerceAtLeast(1)
        Box(
            modifier = Modifier
                .offset(x = segW * animatedIdx)
                .width(segW)
                .fillMaxHeight()
                .clip(shape)
                .background(AccentPastel)
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, label ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .clickable(enabled = enabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color(0xFFFFFFFF) else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    leading: ImageBitmap? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF141416))
            .padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (leading != null) {
            Image(bitmap = leading, contentDescription = null, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = TextMuted, fontSize = 12.sp)
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFFFFFFFF),
                checkedTrackColor = AccentPastel,
                uncheckedThumbColor = Color(0xFFA0A6B8),
                uncheckedTrackColor = Color(0x24FFFFFF),
                uncheckedBorderColor = Color(0x36FFFFFF)
            )
        )
    }
}

// =============================================================================
//  Floating Tap-or-Drag Morphing Liquid Glass 6-Tab Dock
// =============================================================================
@Composable
private fun FloatingGlassDock(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        "Home" to Icons.Rounded.Home,
        "Faces" to Icons.Rounded.Face,
        "Canvas" to Icons.Rounded.Brush,
        "Time" to Icons.Rounded.AccessAlarm,
        "Alerts" to Icons.Rounded.Notifications,
        "Config" to Icons.Rounded.Tune
    )
    val count = items.size
    var isDragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(selectedTab.toFloat()) }

    LaunchedEffect(selectedTab) {
        if (!isDragging) dragPos = selectedTab.toFloat()
    }

    val animatedIndex by animateFloatAsState(
        targetValue = if (isDragging) dragPos else selectedTab.toFloat(),
        animationSpec = if (isDragging) {
            spring(dampingRatio = 0.85f, stiffness = 1200f)
        } else {
            spring(dampingRatio = 0.68f, stiffness = 360f)
        },
        label = "dockCapsulePos"
    )
    val travelDist = abs(animatedIndex - selectedTab.toFloat()).coerceIn(0f, 1.5f)
    val pillScaleY by animateFloatAsState(
        targetValue = if (isDragging) 1.07f else (1f - travelDist * 0.06f),
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "dockScaleY"
    )
    val pillScaleX by animateFloatAsState(
        targetValue = if (isDragging) 1.08f else (1f + travelDist * 0.14f),
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "dockScaleX"
    )

    val dockShape = RoundedCornerShape(999.dp)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(dockShape)
            .background(Color(0xFF0E0E10))
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x14FFFFFF))),
                dockShape
            )
            .padding(5.dp)
            .pointerInput(count) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val slot = (offset.x / size.width.toFloat()) * count
                        dragPos = (slot - 0.5f).coerceIn(0f, (count - 1).toFloat())
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val slot = (change.position.x / size.width.toFloat()) * count
                        val clamped = (slot - 0.5f).coerceIn(0f, (count - 1).toFloat())
                        if (clamped.roundToInt() != dragPos.roundToInt()) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        dragPos = clamped
                    },
                    onDragEnd = {
                        isDragging = false
                        val target = dragPos.roundToInt().coerceIn(0, count - 1)
                        onSelect(target)
                    },
                    onDragCancel = { isDragging = false }
                )
            }
    ) {
        val tabW = maxWidth / count
        val capsuleX = with(density) { (tabW * animatedIndex).toPx() }

        // Morphing translucent crystal capsule
        Box(
            modifier = Modifier
                .width(tabW)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = capsuleX
                    scaleX = pillScaleX
                    scaleY = pillScaleY
                }
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            AccentPastel.copy(alpha = 0.28f),
                            AccentPastel.copy(alpha = 0.14f)
                        )
                    )
                )
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(AccentPastel.copy(alpha = 0.65f), AccentPastel.copy(alpha = 0.18f))
                    ),
                    dockShape
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { idx, (label, icon) ->
                val proximity = (1f - abs(animatedIndex - idx)).coerceIn(0f, 1f)
                val selected = idx == selectedTab
                val contentColor = if (proximity > 0.5f) AccentPastel else TextMuted
                val iconScale = 1f + proximity * 0.12f

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(dockShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = contentColor,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                                translationY = -proximity * 2.0f
                            }
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        color = contentColor,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// =============================================================================
//  Real Animated 128x64 OLED Sprite Renderer (Flush 2:1 Alignment)
// =============================================================================
@Composable
private fun FaceOledArtwork(
    faceName: String,
    inverted: Boolean,
    animTick: Int,
    modifier: Modifier = Modifier,
    mirrorHoriz: Boolean = false
) {
    val ctx = LocalContext.current
    val spriteKey = remember(faceName) {
        "face_" + faceName.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_")
    }
    val spriteBitmap: ImageBitmap? = remember(spriteKey) {
        val resId = ctx.resources.getIdentifier(spriteKey, "drawable", ctx.packageName)
        if (resId != 0) {
            val opts = BitmapFactory.Options().apply { inScaled = false }
            BitmapFactory.decodeResource(ctx.resources, resId, opts)?.asImageBitmap()
        } else {
            null
        }
    }

    val invertFilter = remember(inverted) {
        if (!inverted) null
        else ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            if (mirrorHoriz) scaleX = -1f
        }
    ) {
        val bg = if (inverted) Color.White else Color.Black
        val fg = if (inverted) Color.Black else Color.White
        drawRect(bg)

        if (spriteBitmap != null && spriteBitmap.height >= 64) {
            val frameH = (spriteBitmap.width / 2).coerceAtLeast(1)
            val totalFrames = (spriteBitmap.height / frameH).coerceAtLeast(1)
            val fIdx = animTick % totalFrames
            drawImage(
                image = spriteBitmap,
                srcOffset = IntOffset(0, fIdx * frameH),
                srcSize = IntSize(spriteBitmap.width, frameH),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = FilterQuality.None,
                colorFilter = invertFilter
            )
        } else if (faceName.equals("Meteor", ignoreCase = true)) {
            // Crisp live shooting-star animation for procedural Meteor face
            val stars = listOf(
                Triple(0.15f, 0.22f, 1.0f),
                Triple(0.45f, 0.14f, 1.3f),
                Triple(0.78f, 0.30f, 0.9f),
                Triple(0.32f, 0.65f, 1.1f),
                Triple(0.72f, 0.72f, 1.2f)
            )
            stars.forEachIndexed { idx, (sx, sy, spd) ->
                val phase = ((animTick * 0.08f * spd) + idx * 0.23f) % 1.4f
                val hx = size.width * ((sx + phase * 0.65f) % 1.15f)
                val hy = size.height * ((sy + phase * 0.55f) % 1.15f)
                val tailLen = size.width * 0.16f
                drawLine(
                    color = fg,
                    start = Offset(hx, hy),
                    end = Offset(hx - tailLen, hy - tailLen * 0.55f),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )
                drawCircle(fg, radius = 2.4f, center = Offset(hx, hy))
            }
        } else {
            // Clean minimalist OLED eye fallback
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = fg,
                topLeft = Offset(w * 0.24f, h * 0.24f),
                size = Size(w * 0.52f, h * 0.52f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.2f, h * 0.2f)
            )
        }
    }
}

// =============================================================================
//  Live Dual-OLED Hardware Preview (Top of Home)
// =============================================================================
@Composable
private fun DualOledHardwarePreview(kState: KeychainState, isConnected: Boolean) {
    var animTick by remember { mutableStateOf(0) }
    val canvasVersion by KeychainBleManager.canvasVersion.collectAsState()

    LaunchedEffect(Unit) {
        while (true) {
            delay(140L)
            animTick++
        }
    }

    val faceNameL = kState.faces.getOrElse(kState.faceL) { "Flame" }
    val faceNameR = kState.faces.getOrElse(kState.faceR) { faceNameL }

    GlassPanel(padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Dual OLED preview", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = if (isConnected) "Live" else "Preview",
                color = if (isConnected) AccentConnected else TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SingleOledLens(
                label = "Left · ${KeychainProtocol.MODE_LABELS.getOrElse(kState.modeL) { "Face" }}",
                mode = kState.modeL,
                faceName = faceNameL,
                mirrorFace = false,
                kState = kState,
                animTick = animTick,
                canvasVersion = canvasVersion,
                modifier = Modifier.weight(1f)
            )
            SingleOledLens(
                label = "Right · ${KeychainProtocol.MODE_LABELS.getOrElse(kState.modeR) { "Auto" }}",
                mode = kState.modeR,
                faceName = faceNameR,
                mirrorFace = kState.mirrorR,
                kState = kState,
                animTick = animTick,
                canvasVersion = canvasVersion,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SingleOledLens(
    label: String,
    mode: Int,
    faceName: String,
    mirrorFace: Boolean,
    kState: KeychainState,
    animTick: Int,
    canvasVersion: Int,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val effectiveMode = if (mode == 0) {
        when {
            kState.drawMode -> 6
            kState.musicPlaying -> 2
            else -> 1
        }
    } else mode

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, Color(0x34FFFFFF), shape),
            contentAlignment = Alignment.Center
        ) {
            when (effectiveMode) {
                7 -> Text("OFF", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                3 -> {
                    val fmt = if (kState.use24) "HH:mm" else "h:mm a"
                    val nowStr = SimpleDateFormat(fmt, Locale.US).format(Date())
                    Text(nowStr, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                4 -> {
                    val tStr = kState.tempC?.let { "${it.roundToInt()}\u00B0C" } ?: "--\u00B0C"
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(kState.city.take(8).uppercase(Locale.US), color = TextSecondary, fontSize = 10.sp)
                        Text(tStr, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
                2 -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = kState.trackTitle,
                            color = TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = kState.liveLyric.removePrefix("~ "),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                                        drawRect(fg, Offset(x * pxW, y * pxH), Size(pxW + 0.5f, pxH + 0.5f))
                                    }
                                }
                            }
                        }
                    }
                }
                5 -> Text(kState.deviceName, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                else -> FaceOledArtwork(
                    faceName = faceName,
                    inverted = kState.invFace,
                    animTick = animTick,
                    mirrorHoriz = mirrorFace,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(label, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// =============================================================================
//  TAB 0: HOME (Dual-OLED Preview, Setup/Disconnected Banner, Now Playing, Quick)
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
            .padding(horizontal = 18.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        DualOledHardwarePreview(kState = kState, isConnected = isConnected)

        // Disconnected banner (clear call to action)
        if (!isConnected) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF141416))
                    .border(1.dp, AccentPastel.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Keychain not connected", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = bleError ?: "Connect your keychain over Bluetooth to control screens.",
                        color = if (bleError != null) AccentDestructive else TextMuted,
                        fontSize = 12.sp
                    )
                }
                GlassActionButton(
                    text = "Connect",
                    primary = true,
                    onClick = { if (!blePermOk) onRequestPermissions() else onOpenPair() }
                )
            }
        }

        // First-time permissions checklist (auto-hides once granted)
        if (!blePermOk || !notifAccessOk || !batteryOk) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Finish setup")
                if (!blePermOk) {
                    GlassActionButton(
                        text = "1. Allow Bluetooth",
                        primary = true,
                        icon = Icons.Rounded.Bluetooth,
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!notifAccessOk) {
                    GlassActionButton(
                        text = "2. Allow Music & Alerts",
                        primary = blePermOk,
                        icon = Icons.Rounded.Notifications,
                        onClick = {
                            ctx.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!batteryOk) {
                    GlassActionButton(
                        text = "3. Allow unrestricted background sync",
                        icon = Icons.Rounded.BatteryChargingFull,
                        onClick = { openBatteryOptimizationSettings(ctx) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Now Playing & Live Lyrics Panel
        GlassPanel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AccentPastel, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Now playing", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = when {
                        !kState.musicPlaying -> "Idle"
                        kState.musicPaused -> "Paused"
                        kState.hasSyncedLyrics -> "Synced"
                        kState.hasLyrics -> "Plain lyrics"
                        else -> "Playing"
                    },
                    color = if (kState.musicPlaying && !kState.musicPaused) AccentPastel else TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = kState.trackTitle,
                color = TextPrimary,
                fontSize = 17.sp,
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
                    .heightIn(min = 66.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x9904060C))
                    .border(1.dp, AccentPastel.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = kState.liveLyric.removePrefix("~ "),
                    color = AccentPastel,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(14.dp))
            val offsetSec = kState.lyricOffsetDeci / 10.0
            val offsetLabel = String.format(Locale.US, "%+.1fs", offsetSec)
            if (kState.trackTitle != "Nothing Playing") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lyrics early / late", color = TextSecondary, fontSize = 13.sp)
                Text(offsetLabel, color = AccentPastel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                    enabled = isConnected && kState.lyricOffsetDeci != 0,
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
            Text("Lyric animation", color = TextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            GlassSegmentedControl(
                options = KeychainProtocol.LYRIC_ANIM_LABELS,
                selectedIndex = kState.lyricAnim.coerceIn(0, 2),
                enabled = isConnected,
                onSelect = { KeychainBleManager.sendCommand("LA,$it") }
            )

            Spacer(Modifier.height(12.dp))
            Text("Hindi lyrics language", color = TextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            GlassSegmentedControl(
                options = KeychainProtocol.LYRIC_MODE_LABELS,
                selectedIndex = lyricMode,
                onSelect = { idx ->
                    lyricMode = idx
                    KeychainPrefs.setLyricMode(ctx, idx)
                    KeychainCompanionService.refreshLyricsNow()
                }
            )
            }
        }

        // Open Quick Actions (Frameless)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = "Quick actions")
            GlassActionButton(
                text = "Sync time & weather",
                primary = true,
                enabled = isConnected,
                icon = Icons.Rounded.Refresh,
                onClick = {
                    KeychainBleManager.syncTimeNow()
                    KeychainCompanionService.triggerWeatherSync()
                },
                modifier = Modifier.fillMaxWidth()
            )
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "Lyrics",
                    enabled = isConnected,
                    icon = Icons.Rounded.MusicNote,
                    onClick = { KeychainBleManager.sendCommand("PK,3") },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Charge FX",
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
//  TAB 1: FACES (Open Controls + Per-Face Shuffle Pool Picker + Live 2:1 OLEDs)
// =============================================================================
@Composable
private fun FacesTab(kState: KeychainState, isConnected: Boolean) {
    var targetIdx by remember { mutableStateOf(0) } // 0=Both, 1=Left, 2=Right
    var editShufflePool by remember { mutableStateOf(false) }
    var animTick by remember { mutableStateOf(0) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        while (true) {
            delay(130L)
            animTick++
        }
    }

    val allMask = if (kState.faces.isEmpty()) 0x3FFF else ((1 shl kState.faces.size) - 1)
    val effectiveMask = if ((kState.shuffleMask and allMask) == 0) allMask else (kState.shuffleMask and allMask)
    val selectedShuffleCount = (0 until kState.faces.size).count { ((effectiveMask shr it) and 1) == 1 }

    fun toggleShuffleFace(idx: Int) {
        if (!isConnected) return
        val bit = 1 shl idx
        val nextMask = effectiveMask xor bit
        if ((nextMask and allMask) == 0) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        KeychainBleManager.sendCommand("X,$nextMask")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
    ) {
        SectionHeader(title = "Eye animations", trailing = "${kState.faces.size} available")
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
            subtitle = "Cycle automatically across selected faces ($selectedShuffleCount of ${kState.faces.size})",
            checked = kState.shuffleOn,
            enabled = isConnected,
            onCheckedChange = {
                KeychainBleManager.sendCommand("H,${if (it) 1 else 0}")
                if (!it) editShufflePool = false
            }
        )

        // Shuffle Pool Picker Bar
        AnimatedVisibility(visible = kState.shuffleOn || editShufflePool) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassActionButton(
                    text = if (editShufflePool) "Done picking ($selectedShuffleCount)" else "Pick shuffle faces",
                    primary = editShufflePool,
                    enabled = isConnected,
                    icon = if (editShufflePool) Icons.Rounded.Check else Icons.Rounded.AutoAwesome,
                    onClick = { editShufflePool = !editShufflePool },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Select all",
                    enabled = isConnected && selectedShuffleCount < kState.faces.size,
                    onClick = { KeychainBleManager.sendCommand("X,$allMask") }
                )
            }
        }

        GlassSwitchRow(
            title = "Invert OLED colours",
            checked = kState.invFace,
            enabled = isConnected,
            onCheckedChange = { KeychainBleManager.sendCommand("IF,${if (it) 1 else 0}") }
        )

        if (editShufflePool) {
            Text(
                text = "Tap any face below to include or exclude it from Auto Shuffle (at least 1 required).",
                color = AccentPastel,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 112.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(kState.faces) { idx, name ->
                val inShuffle = ((effectiveMask shr idx) and 1) == 1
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
                val tileInteraction = remember { MutableInteractionSource() }
                val tilePressed by tileInteraction.collectIsPressedAsState()
                val tileScale by animateFloatAsState(
                    targetValue = if (tilePressed) 0.95f else 1f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
                    label = "faceTileScale$idx"
                )
                val oledShape = RoundedCornerShape(16.dp)
                val highlightBorder = if (editShufflePool) inShuffle else isSelected
                val dimExcluded = editShufflePool && !inShuffle

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (!isConnected) 0.55f else if (dimExcluded) 0.45f else 1f)
                        .graphicsLayer { scaleX = tileScale; scaleY = tileScale }
                        .clickable(
                            interactionSource = tileInteraction,
                            indication = null,
                            enabled = isConnected
                        ) {
                            if (editShufflePool) {
                                toggleShuffleFace(idx)
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                KeychainBleManager.sendCommand("H,0")
                                when (targetIdx) {
                                    1 -> KeychainBleManager.sendCommand("FL,$idx")
                                    2 -> KeychainBleManager.sendCommand("FR,$idx")
                                    else -> KeychainBleManager.sendCommand("FB,$idx")
                                }
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f)
                            .clip(oledShape)
                            .background(Color.Black)
                            .border(
                                width = if (highlightBorder) 2.dp else 1.dp,
                                color = if (highlightBorder) AccentPastel else Color(0x28FFFFFF),
                                shape = oledShape
                            )
                    ) {
                        FaceOledArtwork(
                            faceName = name,
                            inverted = kState.invFace,
                            animTick = animTick,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (editShufflePool) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (inShuffle) AccentPastel else Color(0x99080A10))
                                    .border(1.dp, if (inShuffle) AccentPastel else Color(0x66FFFFFF), CircleShape)
                                    .clickable(enabled = isConnected) { toggleShuffleFace(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (inShuffle) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Included in shuffle",
                                        tint = Color(0xFFFFFFFF),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = name.replace("_", " "),
                            color = if (highlightBorder) AccentPastel else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (highlightBorder) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (editShufflePool) {
                            Text(
                                text = if (inShuffle) "In pool" else "Skip",
                                color = if (inShuffle) AccentPastel else TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else if (badge.isNotEmpty()) {
                            Text(
                                text = badge,
                                color = AccentPastel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
//  TAB 2: CANVAS (Pro Pixel Studio: Shapes, Fill, Symmetry, Grid, Stamps, Photo)
// =============================================================================
@Composable
private fun CanvasTab(kState: KeychainState, isConnected: Boolean) {
    val ctx = LocalContext.current
    val canvasVersion by KeychainBleManager.canvasVersion.collectAsState()
    val canUndo by KeychainBleManager.canUndoCanvas.collectAsState()
    val canRedo by KeychainBleManager.canRedoCanvas.collectAsState()

    // 0=Brush, 1=Eraser, 2=Fill, 3=Line, 4=Rect, 5=Circle
    var toolIdx by remember { mutableStateOf(0) }
    var showShapes by remember { mutableStateOf(false) }
    var filledShape by remember { mutableStateOf(false) }
    var mirrorX by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(false) }
    var penSize by remember { mutableStateOf(2f) }
    var stampText by remember { mutableStateOf("") }
    var clearFirst by remember { mutableStateOf(KeychainPrefs.isClearBeforeStamp(ctx)) }
    var lastSendMs by remember { mutableStateOf(0L) }
    var prevPt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var shapeStart by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var shapeEnd by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openInputStream(uri)?.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    if (bmp != null) {
                        KeychainBleManager.importBitmapDithered(bmp)
                        bmp.recycle()
                    }
                }
            } catch (_: Exception) {}
        }
    }

    val toolItems = listOf(
        0 to ("Brush" to Icons.Rounded.Brush),
        1 to ("Eraser" to Icons.Rounded.AutoAwesome),
        2 to ("Fill" to Icons.Rounded.FormatColorFill),
        3 to ("Line" to Icons.Rounded.ShowChart),
        4 to ("Rect" to Icons.Rounded.CropSquare),
        5 to ("Circle" to Icons.Rounded.RadioButtonUnchecked),
        6 to ("Triangle" to Icons.Rounded.PlayArrow),
        7 to ("Diamond" to Icons.Rounded.CropSquare),
        8 to ("Star" to Icons.Rounded.AutoAwesome),
        9 to ("Heart" to Icons.Rounded.Face),
        10 to ("Hexagon" to Icons.Rounded.RadioButtonUnchecked),
        11 to ("Arrow" to Icons.Rounded.SwapHoriz)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(
                title = "Pixel canvas",
                trailing = if (mirrorX) "128 \u00D7 64 · Mirror" else "128 \u00D7 64",
                trailingColor = if (mirrorX) AccentPastel else TextMuted
            )

            val padShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(padShape)
                    .background(Color.Black)
                    .border(1.5.dp, AccentPastel.copy(alpha = 0.45f), padShape)
                    .pointerInput(toolIdx, penSize, mirrorX, isConnected) {
                        detectTapGestures { offset ->
                            val x = ((offset.x / size.width) * 128f).toInt().coerceIn(0, 127)
                            val y = ((offset.y / size.height) * 64f).toInt().coerceIn(0, 63)
                            if (toolIdx == 2) {
                                KeychainBleManager.floodFillLocal(x, y, erase = false)
                            } else if (toolIdx == 0 || toolIdx == 1) {
                                val erase = (toolIdx == 1)
                                val sz = penSize.roundToInt()
                                KeychainBleManager.saveCanvasUndoPoint()
                                KeychainBleManager.drawDotLocal(x, y, sz, erase, mirrorX)
                                if (isConnected) {
                                    if (mirrorX) KeychainBleManager.pushFullCanvasFrame()
                                    else KeychainBleManager.sendCommand("${if (erase) "E" else "P"},$x,$y,$sz", reliable = false)
                                }
                            }
                        }
                    }
                    .pointerInput(toolIdx, penSize, mirrorX, filledShape, isConnected) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val x = ((offset.x / size.width) * 128f).toInt().coerceIn(0, 127)
                                val y = ((offset.y / size.height) * 64f).toInt().coerceIn(0, 63)
                                if (toolIdx >= 3) {
                                    shapeStart = x to y
                                    shapeEnd = x to y
                                } else if (toolIdx == 0 || toolIdx == 1) {
                                    prevPt = x to y
                                    val erase = (toolIdx == 1)
                                    val sz = penSize.roundToInt()
                                    KeychainBleManager.saveCanvasUndoPoint()
                                    KeychainBleManager.drawDotLocal(x, y, sz, erase, mirrorX)
                                    if (isConnected && !mirrorX) {
                                        KeychainBleManager.sendCommand("${if (erase) "E" else "P"},$x,$y,$sz", reliable = false)
                                    }
                                }
                            },
                            onDragEnd = {
                                if (toolIdx >= 3 && shapeStart != null && shapeEnd != null) {
                                    val (sx, sy) = shapeStart!!
                                    val (ex, ey) = shapeEnd!!
                                    val sz = penSize.roundToInt()
                                    when (toolIdx) {
                                        3 -> {
                                            KeychainBleManager.saveCanvasUndoPoint()
                                            KeychainBleManager.drawLineLocal(sx, sy, ex, ey, sz, erase = false, mirrorX = mirrorX)
                                            if (isConnected) KeychainBleManager.pushFullCanvasFrame()
                                        }
                                        4 -> KeychainBleManager.drawRectLocal(sx, sy, ex, ey, sz, filledShape)
                                        5 -> KeychainBleManager.drawCircleLocal(sx, sy, ex, ey, sz, filledShape)
                                        else -> KeychainBleManager.drawShapeLocal(shapeOutline(toolIdx, sx, sy, ex, ey), sz, filledShape, mirrorX)
                                    }
                                } else if (toolIdx == 0 || toolIdx == 1) {
                                    if (isConnected) KeychainBleManager.pushFullCanvasFrame()
                                }
                                prevPt = null
                                shapeStart = null
                                shapeEnd = null
                            },
                            onDragCancel = {
                                prevPt = null
                                shapeStart = null
                                shapeEnd = null
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val x = ((change.position.x / size.width) * 128f).toInt().coerceIn(0, 127)
                                val y = ((change.position.y / size.height) * 64f).toInt().coerceIn(0, 63)
                                if (toolIdx >= 3) {
                                    shapeEnd = x to y
                                } else if (toolIdx == 0 || toolIdx == 1) {
                                    val (lx, ly) = prevPt ?: (x to y)
                                    if (x == lx && y == ly) return@detectDragGestures
                                    val erase = (toolIdx == 1)
                                    val sz = penSize.roundToInt()
                                    KeychainBleManager.drawLineLocal(lx, ly, x, y, sz, erase, mirrorX)
                                    val now = System.currentTimeMillis()
                                    if (isConnected && !mirrorX && now - lastSendMs >= 22L) {
                                        lastSendMs = now
                                        KeychainBleManager.sendCommand(
                                            "${if (erase) "EL" else "L"},$lx,$ly,$x,$y,$sz",
                                            reliable = false
                                        )
                                    }
                                    prevPt = x to y
                                }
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

                    if (showGrid) {
                        val gridCol = AccentPastel.copy(alpha = 0.27f)
                        for (gx in 8 until 128 step 8) {
                            drawLine(gridCol, Offset(gx * pxW, 0f), Offset(gx * pxW, size.height), strokeWidth = 1f)
                        }
                        for (gy in 8 until 64 step 8) {
                            drawLine(gridCol, Offset(0f, gy * pxH), Offset(size.width, gy * pxH), strokeWidth = 1f)
                        }
                    }
                    if (mirrorX) {
                        drawLine(
                            AccentPastel.copy(alpha = 0.45f),
                            Offset(size.width / 2f, 0f),
                            Offset(size.width / 2f, size.height),
                            strokeWidth = 1.5f
                        )
                    }

                    val sPt = shapeStart
                    val ePt = shapeEnd
                    if (toolIdx >= 3 && sPt != null && ePt != null) {
                        val p0 = Offset(sPt.first * pxW, sPt.second * pxH)
                        val p1 = Offset(ePt.first * pxW, ePt.second * pxH)
                        val ghost = AccentPastel.copy(alpha = 0.85f)
                        when (toolIdx) {
                            3 -> drawLine(ghost, p0, p1, strokeWidth = (penSize * pxW).coerceAtLeast(2f), cap = StrokeCap.Round)
                            4 -> {
                                val tl = Offset(minOf(p0.x, p1.x), minOf(p0.y, p1.y))
                                val sz = Size(abs(p1.x - p0.x), abs(p1.y - p0.y))
                                if (filledShape) drawRect(ghost.copy(alpha = 0.45f), tl, sz)
                                else drawRect(ghost, tl, sz, style = Stroke(width = 2.5f))
                            }
                            5 -> {
                                val radPx = kotlin.math.hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                                if (filledShape) drawCircle(ghost.copy(alpha = 0.45f), radPx, p0)
                                else drawCircle(ghost, radPx, p0, style = Stroke(width = 2.5f))
                            }
                            else -> {
                                val pts = shapeOutline(toolIdx, sPt.first, sPt.second, ePt.first, ePt.second)
                                pts.indices.forEach { i ->
                                    val a = pts[i]
                                    val b = pts[(i + 1) % pts.size]
                                    drawLine(ghost, Offset(a.first * pxW, a.second * pxH), Offset(b.first * pxW, b.second * pxH), strokeWidth = 2.5f)
                                }
                            }
                        }
                    }
                }
            }

            // 12-Tool Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val shapesName = if (toolIdx >= 3) toolItems[toolIdx].second.first else "Shapes"
                val visible = toolItems.take(3) + (12 to (shapesName to Icons.Rounded.CropSquare)) +
                    (if (showShapes) toolItems.drop(3) else emptyList())
                visible.chunked(3).forEach { rowTools ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        rowTools.forEach { (id, pair) ->
                            val (lbl, ico) = pair
                            val active = toolIdx == id || (id == 12 && toolIdx >= 3)
                            val shape = RoundedCornerShape(999.dp)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(shape)
                                    .background(if (active) AccentPastel else Color(0xFF141416))
                                    .border(1.dp, if (active) AccentPastel else Color(0x26FFFFFF), shape)
                                    .clickable { if (id == 12) showShapes = !showShapes else toolIdx = id }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    ico,
                                    contentDescription = lbl,
                                    tint = if (active) Color(0xFFFFFFFF) else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    lbl,
                                    color = if (active) Color(0xFFFFFFFF) else TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (showShapes) {
        // Quick Pixel Stamps
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "Quick stamps", trailing = "Tap to add")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Heart", "Star", "Smile", "Bolt", "Frame").forEach { kind ->
                    val chipShape = RoundedCornerShape(999.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(chipShape)
                            .background(Color(0xFF141416))
                            .border(1.dp, Color(0x26FFFFFF), chipShape)
                            .clickable { KeychainBleManager.applyCanvasStamp(kind) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(kind, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }

            }
            if (toolIdx >= 4) {
                GlassSwitchRow(
                    title = "Filled shape",
                    subtitle = "Draw solid filled shapes instead of outlines",
                    checked = filledShape,
                    onCheckedChange = { filledShape = it }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Brush size", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = penSize,
                    onValueChange = { penSize = it },
                    valueRange = 1f..7f,
                    steps = 5,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentWhite,
                        activeTrackColor = AccentPastel,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${penSize.roundToInt()} px", color = AccentPastel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            // History & Clear
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "Undo",
                    enabled = canUndo,
                    icon = Icons.Rounded.Undo,
                    onClick = { KeychainBleManager.undoCanvas() },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Redo",
                    enabled = canRedo,
                    icon = Icons.Rounded.Redo,
                    onClick = { KeychainBleManager.redoCanvas() },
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

            // Pro Drawing Assists & Transforms
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "Mirror",
                    primary = mirrorX,
                    icon = Icons.Rounded.Flip,
                    onClick = { mirrorX = !mirrorX },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Grid",
                    primary = showGrid,
                    icon = Icons.Rounded.GridOn,
                    onClick = { showGrid = !showGrid },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Invert",
                    onClick = { KeychainBleManager.invertCanvasPixels() },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionButton(
                    text = "Flip H",
                    onClick = { KeychainBleManager.flipCanvasHorizontal() },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Flip V",
                    onClick = { KeychainBleManager.flipCanvasVertical() },
                    modifier = Modifier.weight(1f)
                )
                GlassActionButton(
                    text = "Photo",
                    primary = true,
                    icon = Icons.Rounded.Image,
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Text Stamp
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "Stamp text")
            OutlinedTextField(
                value = stampText,
                onValueChange = { stampText = it.take(28) },
                placeholder = { Text("Type a short note or name...", color = TextMuted, fontSize = 14.sp) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentPastel,
                    unfocusedBorderColor = Color(0x28FFFFFF),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = GlassSurface,
                    unfocusedContainerColor = GlassSurface,
                    cursorColor = AccentPastel
                ),
                modifier = Modifier.fillMaxWidth()
            )
            GlassSwitchRow(
                title = "Clear canvas before stamping",
                subtitle = "Prevents new text from overlapping old drawings",
                checked = clearFirst,
                onCheckedChange = {
                    clearFirst = it
                    KeychainPrefs.setClearBeforeStamp(ctx, it)
                }
            )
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
    if (clearFirst) KeychainBleManager.canvasPixels.fill(false)
    val bmp = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.drawColor(AndroidColor.BLACK)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = AndroidPaint.Align.CENTER
    }
    var sz = 26f
    paint.textSize = sz
    while (sz > 9f && paint.measureText(text) > 120f) {
        sz -= 1f
        paint.textSize = sz
    }
    val fm = paint.fontMetrics
    val baseline = 32f - (fm.ascent + fm.descent) / 2f
    c.drawText(text, 64f, baseline, paint)
    for (y in 0 until 64) {
        val row = y * 128
        for (x in 0 until 128) {
            if ((bmp.getPixel(x, y) and 0xFF) > 110) {
                KeychainBleManager.canvasPixels[row + x] = true
            }
        }
    }
    bmp.recycle()
    KeychainBleManager.drawDotLocal(0, 0, 0, erase = !KeychainBleManager.canvasPixels[0])
}

// =============================================================================
//  TAB 3: TIME (Dedicated Alarm, Countdown Timer & Stopwatch — Phone Beeps!)
// =============================================================================
@Composable
private fun TimeTab(kState: KeychainState, isConnected: Boolean) {
    val ctx = LocalContext.current
    val alarmsVersion by KeychainPrefs.alarmsVersion.collectAsState()
    val isRinging by PhoneAlarmPlayer.isRinging.collectAsState()
    val laps by KeychainBleManager.stopwatchLaps.collectAsState()

    var subTab by remember { mutableStateOf(0) } // 0=Alarm, 1=Timer, 2=Stopwatch
    var showAddAlarm by remember { mutableStateOf(false) }

    var customMin by remember { mutableStateOf(5) }
    var customSec by remember { mutableStateOf(0) }

    val alarms = remember(alarmsVersion) { KeychainPrefs.getAlarms(ctx) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        SectionHeader(
            title = "Time tools",
            trailing = "Beeps on phone",
            trailingColor = AccentPastel
        )

        GlassSegmentedControl(
            options = listOf("Alarm", "Timer", "Stopwatch"),
            selectedIndex = subTab,
            onSelect = { subTab = it }
        )

        when (subTab) {
            0 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassActionButton(
                        text = "Add alarm",
                        primary = true,
                        icon = Icons.Rounded.Add,
                        onClick = { showAddAlarm = true },
                        modifier = Modifier.weight(1f)
                    )
                    GlassActionButton(
                        text = if (isRinging) "Stop beep" else "Test beep",
                        destructive = isRinging,
                        icon = if (isRinging) Icons.Rounded.VolumeOff else Icons.Rounded.NotificationsActive,
                        onClick = {
                            if (isRinging) {
                                PhoneAlarmPlayer.stopRinging()
                                KeychainBleManager.dismissNotification()
                            } else {
                                PhoneAlarmPlayer.startRinging(ctx, "Test alarm sound")
                            }
                        },
                        modifier = Modifier.weight(0.9f)
                    )
                }

                if (alarms.isEmpty()) {
                    GlassPanel {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, tint = AccentPastel, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("No alarms yet", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Alarms ring on your phone and pop up on both keychain OLEDs.",
                                color = TextMuted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        alarms.forEach { alarm ->
                            val timeDisplay = if (kState.use24) {
                                String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minute)
                            } else {
                                val h12 = if (alarm.hour % 12 == 0) 12 else alarm.hour % 12
                                val ampm = if (alarm.hour < 12) "AM" else "PM"
                                String.format(Locale.US, "%d:%02d %s", h12, alarm.minute, ampm)
                            }
                            GlassPanel(padding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text(
                                            text = timeDisplay,
                                            color = if (alarm.enabled) TextPrimary else TextMuted,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${alarm.label.ifBlank { "Alarm" }} · ${if (alarm.repeatDaily) "Daily" else "Once"}",
                                            color = if (alarm.enabled) AccentPastel else TextMuted,
                                            fontSize = 13.sp
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = alarm.enabled,
                                            onCheckedChange = { on ->
                                                val next = alarms.map { if (it.id == alarm.id) it.copy(enabled = on) else it }
                                                KeychainPrefs.saveAlarms(ctx, next)
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color(0xFFFFFFFF),
                                                checkedTrackColor = AccentPastel,
                                                uncheckedThumbColor = Color(0xFFA0A6B8),
                                                uncheckedTrackColor = Color(0x24FFFFFF),
                                                uncheckedBorderColor = Color(0x36FFFFFF)
                                            )
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    KeychainPrefs.saveAlarms(ctx, alarms.filterNot { it.id == alarm.id })
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete alarm", tint = AccentDestructive, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val tmSec = ((kState.tmLeftMs + 999L) / 1000L).coerceAtLeast(0L)
                val tmFormatted = "%02d:%02d".format(tmSec / 60, tmSec % 60)
                val hasActiveTimer = kState.tmRun || kState.tmAlarm || (kState.tmLeftMs in 1 until kState.tmDurMs)

                GlassPanel {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (kState.tmAlarm) "TIME'S UP" else if (!hasActiveTimer) "%02d:%02d".format(customMin, customSec) else tmFormatted,
                            color = if (kState.tmAlarm) AccentDestructive else AccentWhite,
                            fontSize = 46.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                kState.tmAlarm -> "Ringing on phone · Press D2 or Stop"
                                kState.tmRun -> "Running on keychain"
                                hasActiveTimer -> "Paused"
                                else -> "Ready · Phone beeps when done"
                            },
                            color = if (kState.tmAlarm) AccentDestructive else TextMuted,
                            fontSize = 13.sp
                        )

                        if (hasActiveTimer) {
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                if (!kState.tmAlarm) {
                                    GlassActionButton(
                                        text = if (kState.tmRun) "Pause" else "Resume",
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
                                    enabled = isConnected || isRinging,
                                    icon = if (kState.tmAlarm) Icons.Rounded.AlarmOff else Icons.Rounded.Refresh,
                                    onClick = {
                                        PhoneAlarmPlayer.stopRinging()
                                        if (isConnected) KeychainBleManager.sendCommand("TM,R")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Quick presets")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("30s" to 30, "1m" to 60, "5m" to 300, "10m" to 600, "25m" to 1500).forEach { (lbl, secs) ->
                            val chipShape = RoundedCornerShape(999.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .alpha(if (isConnected) 1f else 0.45f)
                                    .clip(chipShape)
                                    .background(Color(0xFF141416))
                                    .border(1.dp, Color(0x28FFFFFF), chipShape)
                                    .clickable(enabled = isConnected) {
                                        KeychainBleManager.sendCommand("TM,S,$secs")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Custom timer")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        TimeUnitStepper(
                            label = "Minutes",
                            valueText = "%02d".format(customMin),
                            onMinus = { customMin = (customMin - 1).coerceAtLeast(0) },
                            onPlus = { customMin = (customMin + 1).coerceAtMost(180) },
                            modifier = Modifier.weight(1f)
                        )
                        TimeUnitStepper(
                            label = "Seconds",
                            valueText = "%02d".format(customSec),
                            onMinus = { customSec = (customSec - 15 + 60) % 60 },
                            onPlus = { customSec = (customSec + 15) % 60 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val totalSecs = customMin * 60 + customSec
                    GlassActionButton(
                        text = "Start %02d:%02d timer".format(customMin, customSec),
                        primary = true,
                        enabled = isConnected && totalSecs > 0,
                        icon = Icons.Rounded.Timer,
                        onClick = { KeychainBleManager.sendCommand("TM,S,$totalSecs") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            else -> {
                val swSec = kState.swMs / 1000L
                val swStr = "%02d:%02d.%d".format(swSec / 60, swSec % 60, (kState.swMs / 100L) % 10L)

                GlassPanel {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = swStr,
                            color = AccentWhite,
                            fontSize = 46.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (kState.swRun) "Running on keychain" else "Stopwatch",
                            color = if (kState.swRun) AccentPastel else TextMuted,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(16.dp))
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
                                text = "Lap",
                                enabled = isConnected && kState.swRun,
                                onClick = { KeychainBleManager.addStopwatchLap(kState.swMs) },
                                modifier = Modifier.weight(0.7f)
                            )
                            GlassActionButton(
                                text = "Reset",
                                enabled = isConnected && (kState.swMs > 0L || kState.swRun || laps.isNotEmpty()),
                                onClick = {
                                    KeychainBleManager.sendCommand("SW,R")
                                    KeychainBleManager.clearStopwatchLaps()
                                },
                                modifier = Modifier.weight(0.75f)
                            )
                        }
                    }
                }

                if (laps.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(title = "Laps", trailing = "${laps.size} recorded")
                        laps.forEachIndexed { i, lapMs ->
                            val ls = lapMs / 1000L
                            val lapTxt = "%02d:%02d.%d".format(ls / 60, ls % 60, (lapMs / 100L) % 10L)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x14FFFFFF))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Lap ${laps.size - i}", color = TextSecondary, fontSize = 14.sp)
                                Text(lapTxt, color = AccentPastel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddAlarm) {
        AddAlarmDialog(
            use24 = kState.use24,
            onDismiss = { showAddAlarm = false },
            onSave = { newAlarm ->
                KeychainPrefs.saveAlarms(ctx, alarms + newAlarm)
                showAddAlarm = false
            }
        )
    }
}

@Composable
private fun TimeUnitStepper(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0x1EFFFFFF))
                    .clickable { onMinus() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
            Text(valueText, color = AccentPastel, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0x1EFFFFFF))
                    .clickable { onPlus() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AddAlarmDialog(
    use24: Boolean,
    onDismiss: () -> Unit,
    onSave: (KeychainAlarm) -> Unit
) {
    val nowCal = remember { java.util.Calendar.getInstance() }
    var hour by remember { mutableStateOf(nowCal.get(java.util.Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableStateOf((nowCal.get(java.util.Calendar.MINUTE) + 1) % 60) }
    var label by remember { mutableStateOf("Wake up") }
    var repeatDaily by remember { mutableStateOf(false) }

    val previewTime = if (use24) {
        String.format(Locale.US, "%02d:%02d", hour, minute)
    } else {
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        val ap = if (hour < 12) "AM" else "PM"
        String.format(Locale.US, "%d:%02d %s", h12, minute, ap)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141416),
        title = { Text("New alarm · $previewTime", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    TimeUnitStepper(
                        label = "Hour",
                        valueText = "%02d".format(hour),
                        onMinus = { hour = (hour + 23) % 24 },
                        onPlus = { hour = (hour + 1) % 24 },
                        modifier = Modifier.weight(1f)
                    )
                    TimeUnitStepper(
                        label = "Minute",
                        valueText = "%02d".format(minute),
                        onMinus = { minute = (minute + 59) % 60 },
                        onPlus = { minute = (minute + 1) % 60 },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(28) },
                    placeholder = { Text("Label (e.g. Class, Gym)", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPastel,
                        unfocusedBorderColor = Color(0x28FFFFFF),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AccentPastel
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassSwitchRow(
                    title = "Repeat daily",
                    checked = repeatDaily,
                    onCheckedChange = { repeatDaily = it }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    KeychainAlarm(
                        hour = hour,
                        minute = minute,
                        label = label.trim().ifBlank { "Alarm" },
                        enabled = true,
                        repeatDaily = repeatDaily
                    )
                )
            }) { Text("Save", color = AccentPastel, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}

// =============================================================================
//  TAB 4: ALERTS (Privacy Guard + Searchable All Installed Apps)
// =============================================================================
@Composable
private fun AlertsTab(isConnected: Boolean, notifAccessOk: Boolean) {
    val ctx = LocalContext.current
    var otpGuard by remember { mutableStateOf(KeychainPrefs.isOtpGuardEnabled(ctx)) }
    var quietUnlocked by remember { mutableStateOf(KeychainPrefs.isQuietWhenUnlocked(ctx)) }
    var allowedSet by remember { mutableStateOf(KeychainPrefs.getAllowedApps(ctx)) }
    var searchQuery by remember { mutableStateOf("") }

    val installedApps = remember {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = LinkedHashMap<String, String>()
        try {
            pm.queryIntentActivities(intent, 0).forEach { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@forEach
                if (pkg != ctx.packageName && pkg !in seen) {
                    val lbl = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                    seen[pkg] = lbl
                }
            }
        } catch (_: Exception) {}
        listOf(
            "com.whatsapp" to "WhatsApp",
            "com.instagram.android" to "Instagram",
            "com.google.android.gm" to "Gmail",
            "com.google.android.calendar" to "Google Calendar",
            "com.google.android.apps.tasks" to "Google Tasks",
            "com.google.android.apps.messaging" to "Messages (SMS)",
            "com.discord" to "Discord",
            "org.telegram.messenger" to "Telegram"
        ).forEach { (pkg, lbl) -> if (pkg !in seen) seen[pkg] = lbl }
        seen.entries.map { it.key to it.value }.sortedWith(
            compareByDescending<Pair<String, String>> { it.first in allowedSet }
                .thenBy { it.second.lowercase(Locale.US) }
        )
    }

    val filteredApps = remember(searchQuery, installedApps, allowedSet) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val base = if (q.isEmpty()) installedApps else installedApps.filter {
            it.second.lowercase(Locale.US).contains(q) || it.first.lowercase(Locale.US).contains(q)
        }
        base.sortedWith(
            compareByDescending<Pair<String, String>> { it.first in allowedSet }
                .thenBy { it.second.lowercase(Locale.US) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!notifAccessOk) {
            GlassActionButton(
                text = "Enable Notification Access",
                primary = true,
                icon = Icons.Rounded.Notifications,
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(title = "Privacy & alerts")
            GlassSwitchRow(
                title = "Block OTPs & banking alerts",
                subtitle = "Hides verification codes and bank messages automatically",
                checked = otpGuard,
                onCheckedChange = {
                    otpGuard = it
                    KeychainPrefs.setOtpGuardEnabled(ctx, it)
                }
            )
            GlassSwitchRow(
                title = "Quiet when phone is unlocked",
                subtitle = "Skip mirroring alerts while you are using your phone",
                checked = quietUnlocked,
                onCheckedChange = {
                    quietUnlocked = it
                    KeychainPrefs.setQuietWhenUnlocked(ctx, it)
                }
            )
            Spacer(Modifier.height(4.dp))
            GlassActionButton(
                text = "Send test alert",
                enabled = isConnected,
                icon = Icons.Rounded.NotificationsActive,
                onClick = {
                    KeychainBleManager.pushNotification(
                        app = "KEYCHAIN",
                        title = "Test Alert",
                        msg = "Notifications are working!",
                        sec = 8
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = "Allowed apps", trailing = "${allowedSet.size} enabled")
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search any installed app...", color = TextMuted, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = TextMuted,
                            modifier = Modifier.clickable { searchQuery = "" }
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentPastel,
                    unfocusedBorderColor = Color(0x28FFFFFF),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = GlassSurface,
                    unfocusedContainerColor = GlassSurface,
                    cursorColor = AccentPastel
                ),
                modifier = Modifier.fillMaxWidth()
            )

            filteredApps.take(40).forEach { (pkg, label) ->
                val on = pkg in allowedSet
                val appIcon = remember(pkg) {
                    try {
                        val d = ctx.packageManager.getApplicationIcon(pkg)
                        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                        d.setBounds(0, 0, 96, 96)
                        d.draw(AndroidCanvas(bmp))
                        bmp.asImageBitmap()
                    } catch (_: Exception) { null }
                }
                GlassSwitchRow(
                    leading = appIcon,
                    title = label,
                    checked = on,
                    onCheckedChange = { checked ->
                        KeychainPrefs.setAppAllowed(ctx, pkg, checked)
                        allowedSet = KeychainPrefs.getAllowedApps(ctx)
                    }
                )
            }
        }
    }
}

// =============================================================================
//  TAB 5: CONFIG (Display, Weather, Power & Collapsible Advanced)
// =============================================================================
@Composable
private fun ConfigTab(kState: KeychainState, isConnected: Boolean, batteryOk: Boolean) {
    val ctx = LocalContext.current
    val logLine by KeychainBleManager.bleLog.collectAsState()

    var briSlider by remember(kState.brightness) { mutableStateOf(kState.brightness.toFloat()) }
    var spdSlider by remember(kState.scrollSpd) { mutableStateOf(kState.scrollSpd.toFloat()) }
    var cityText by remember(kState.city) { mutableStateOf(KeychainPrefs.getWeatherCity(ctx)) }
    var expandLeftMenu by remember { mutableStateOf(false) }
    var expandRightMenu by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var confirmSleep by remember { mutableStateOf(false) }

    fun sendConfigPatch(
        use24: Boolean = kState.use24,
        nightFrom: Int = kState.nightFrom,
        nightTo: Int = kState.nightTo,
        spd: Int = kState.scrollSpd,
        city: String = cityText
    ) {
        val cleanCity = toOledAscii(city, fallbackIfEmpty = "BLR").replace("|", "").take(20)
        KeychainBleManager.sendCommand(
            "CF,${kState.tzMin},${if (use24) 1 else 0},$nightFrom,$nightTo,$spd|$cleanCity"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Display Settings
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = "Accent colour")
            val themeCtx = LocalContext.current
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                AccentChoices.forEach { (name, argb) ->
                    val selected = AccentPastel == Color(argb)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(if (selected) 3.dp else 0.dp, if (selected) Color.White else Color.Transparent, CircleShape)
                            .clickable(onClickLabel = name) {
                                AccentPastel = Color(argb)
                                themeCtx.getSharedPreferences("ui_theme", Context.MODE_PRIVATE)
                                    .edit().putLong("accent", argb).apply()
                            }
                    )
                }
            }
            Text("Or pick any colour on the wheel", color = TextMuted, fontSize = 12.sp)
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AccentWheel { color ->
                    AccentPastel = color
                    val argb = android.graphics.Color.argb(
                        255, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt()
                    ).toLong() and 0xFFFFFFFFL
                    themeCtx.getSharedPreferences("ui_theme", Context.MODE_PRIVATE)
                        .edit().putLong("accent", argb).apply()
                }
            }
            SectionHeader(title = "Displays")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassActionButton(
                        text = "L: ${KeychainProtocol.MODE_LABELS.getOrElse(kState.modeL) { "Face" }}",
                        enabled = isConnected,
                        onClick = { expandLeftMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = expandLeftMenu,
                        onDismissRequest = { expandLeftMenu = false },
                        containerColor = Color(0xFF18181A)
                    ) {
                        KeychainProtocol.MODE_LABELS.forEachIndexed { i, lbl ->
                            DropdownMenuItem(
                                text = { Text(lbl, color = TextPrimary) },
                                onClick = {
                                    expandLeftMenu = false
                                    KeychainBleManager.sendCommand("ML,$i")
                                }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassActionButton(
                        text = "R: ${KeychainProtocol.MODE_LABELS.getOrElse(kState.modeR) { "Auto" }}",
                        enabled = isConnected,
                        onClick = { expandRightMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = expandRightMenu,
                        onDismissRequest = { expandRightMenu = false },
                        containerColor = Color(0xFF18181A)
                    ) {
                        KeychainProtocol.MODE_LABELS.forEachIndexed { i, lbl ->
                            DropdownMenuItem(
                                text = { Text(lbl, color = TextPrimary) },
                                onClick = {
                                    expandRightMenu = false
                                    KeychainBleManager.sendCommand("MR,$i")
                                }
                            )
                        }
                    }
                }
            }

            GlassActionButton(
                text = "Swap left & right screens",
                enabled = isConnected,
                icon = Icons.Rounded.SwapHoriz,
                onClick = { KeychainBleManager.sendCommand("SWP") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Brightness", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = briSlider,
                    enabled = isConnected,
                    onValueChange = { briSlider = it },
                    onValueChangeFinished = { KeychainBleManager.sendCommand("BR,${briSlider.roundToInt()}") },
                    valueRange = 1f..255f,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentWhite,
                        activeTrackColor = AccentPastel,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${(briSlider / 2.55f).roundToInt()}%", color = AccentPastel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Text scroll speed", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = spdSlider,
                    enabled = isConnected,
                    onValueChange = { spdSlider = it },
                    onValueChangeFinished = { sendConfigPatch(spd = spdSlider.roundToInt()) },
                    valueRange = 10f..60f,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentWhite,
                        activeTrackColor = AccentPastel,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${spdSlider.roundToInt()}", color = AccentPastel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            GlassSwitchRow(
                title = "Mirror right face",
                checked = kState.mirrorR,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("MF,${if (it) 1 else 0}") }
            )
            GlassSwitchRow(
                title = "Stay on music while playing",
                checked = kState.stayOnMusic,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("SM,${if (it) 1 else 0}") }
            )
            GlassSwitchRow(
                title = "24-hour clock",
                checked = kState.use24,
                enabled = isConnected,
                onCheckedChange = { sendConfigPatch(use24 = it) }
            )
            GlassSwitchRow(
                title = "Pixel burn-in protection",
                checked = kState.burnShift,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("BS,${if (it) 1 else 0}") }
            )
            GlassSwitchRow(
                title = "Night auto-dim",
                subtitle = "Dims OLEDs between ${"%02d".format(kState.nightFrom)}:00 and ${"%02d".format(kState.nightTo)}:00",
                checked = kState.nightDim,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("ND,${if (it) 1 else 0}") }
            )
        }

        // 2. Weather City
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "Weather location")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = cityText,
                    onValueChange = { cityText = it.take(24) },
                    placeholder = { Text("City name", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPastel,
                        unfocusedBorderColor = Color(0x28FFFFFF),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = GlassSurface,
                        unfocusedContainerColor = GlassSurface,
                        cursorColor = AccentPastel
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

        // 3. Power & Background Reliability
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "Power")
            GlassSwitchRow(
                title = "Eco mode",
                subtitle = "Caps brightness and lowers FPS to extend battery",
                checked = kState.ecoMode,
                enabled = isConnected,
                onCheckedChange = { KeychainBleManager.sendCommand("EC,${if (it) 1 else 0}") }
            )
            if (!batteryOk) {
                GlassActionButton(
                    text = "Allow unrestricted background sync",
                    icon = Icons.Rounded.BatteryChargingFull,
                    onClick = { openBatteryOptimizationSettings(ctx) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            GlassActionButton(
                icon = Icons.Rounded.Warning,
                text = "Put keychain to sleep",
                destructive = true,
                enabled = isConnected,
                onClick = { confirmSleep = true },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 4. Collapsible Advanced Info
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Advanced", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TextMuted
                )
            }
            AnimatedVisibility(visible = showAdvanced) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Text("Latest event: $logLine", color = TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("Keychain Studio v1.5.0", color = TextMuted, fontSize = 12.sp)
                }
            }
        }
    }

    if (confirmSleep) {
        AlertDialog(
            onDismissRequest = { confirmSleep = false },
            containerColor = Color(0xFF141416),
            title = { Text("Put keychain to sleep?", color = TextPrimary) },
            text = { Text("Press the side button (D2) on the keychain whenever you want to wake it back up.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSleep = false
                    KeychainBleManager.sendCommand("ZZ")
                }) { Text("Sleep", color = AccentDestructive, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSleep = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

// =============================================================================
//  Streamlined Pairing Dialog (Numbered PIN Steps, Auto-Close, Forget Confirm)
// =============================================================================
@Composable
private fun PairSheetDialog(
    connState: ConnectionState,
    bleError: String?,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scans by KeychainBleManager.scanResults.collectAsState()
    val isScanning by KeychainBleManager.isScanning.collectAsState()
    val savedAddr = remember(connState) { KeychainPrefs.getDeviceAddr(ctx) }
    val savedName = remember(connState) { KeychainPrefs.getDeviceName(ctx) }
    var confirmForget by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (connState == ConnectionState.DISCONNECTED) {
            KeychainBleManager.startScan()
        }
    }

    // Auto-close smoothly once newly connected
    var sawDisconnected by remember { mutableStateOf(connState != ConnectionState.CONNECTED) }
    LaunchedEffect(connState) {
        if (connState != ConnectionState.CONNECTED) sawDisconnected = true
        else if (sawDisconnected) {
            delay(450L)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141416),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = AccentPastel)
                Spacer(Modifier.width(8.dp))
                Text("Connect Keychain", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (connState == ConnectionState.CONNECTED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentConnected, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Connected to $savedName", color = AccentConnected, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassActionButton(
                            text = "Disconnect",
                            onClick = { KeychainBleManager.disconnect(forgetDevice = false) },
                            modifier = Modifier.weight(1f)
                        )
                        GlassActionButton(
                            text = "Forget",
                            destructive = true,
                            onClick = { confirmForget = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(
                        text = "First-time pairing steps:\n1. Tap your keychain below.\n2. Read the 6-digit PIN on the OLED screen.\n3. Enter that PIN in Android's pairing popup.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )

                    if (!bleError.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = AccentDestructive, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(bleError, color = AccentDestructive, fontSize = 12.sp)
                        }
                    }

                    if (savedAddr != null && scans.none { it.address == savedAddr }) {
                        GlassActionButton(
                            text = "Reconnect $savedName",
                            primary = true,
                            onClick = {
                                KeychainPrefs.setUserDisconnected(ctx, false)
                                KeychainBleManager.autoReconnectIfSaved()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (scans.isEmpty()) {
                        Text(
                            text = if (isScanning) "Searching for nearby keychains..." else "No keychains found yet. Make sure it is powered on.",
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    } else {
                        scans.forEach { entry ->
                            val sigLabel = when {
                                entry.rssi >= -62 -> "Strong signal"
                                entry.rssi >= -78 -> "Good signal"
                                else -> "Weak signal"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF141416))
                                    .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(14.dp))
                                    .clickable { KeychainBleManager.connect(entry.device) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(entry.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(sigLabel, color = AccentPastel, fontSize = 12.sp)
                                }
                                Text("Pair", color = AccentPastel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassActionButton(
                            text = if (isScanning) "Scanning..." else "Scan again",
                            enabled = !isScanning,
                            onClick = { KeychainBleManager.startScan() },
                            modifier = Modifier.weight(1f)
                        )
                        if (savedAddr != null) {
                            GlassActionButton(
                                text = "Forget",
                                destructive = true,
                                onClick = { confirmForget = true },
                                modifier = Modifier.weight(0.75f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
        }
    )

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            containerColor = Color(0xFF141416),
            title = { Text("Forget this keychain?", color = TextPrimary) },
            text = { Text("This disconnects and removes the saved Bluetooth pairing from your phone.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    KeychainBleManager.disconnect(forgetDevice = true)
                }) { Text("Forget", color = AccentDestructive, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}
