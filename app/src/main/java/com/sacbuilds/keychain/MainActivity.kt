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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// =============================================================================
//  Clean Pastel Liquid Glass Palette, Activity Entry & System Helpers
// =============================================================================
private val BgDeep = Color(0xFF05060A)
private val AccentWhite = Color(0xFFFFFFFF)
private val AccentPastel = Color(0xFFB4C5FF)        // Soft pastel periwinkle secondary accent
private val AccentPastelMuted = Color(0xFF8C9FD9)
private val AccentDestructive = Color(0xFFF2A6B3)   // Soft pastel rose for destructive actions
private val GlassSurface = Color(0x52121520)
private val GlassSurfaceElevated = Color(0x6B1A1E2C)
private val GlassBorderTop = Color(0x3DFFFFFF)
private val GlassBorderBottom = Color(0x12FFFFFF)
private val TextPrimary = Color(0xFFF4F6FA)
private val TextSecondary = Color(0xFFB4BAC8)
private val TextMuted = Color(0xFF7D8496)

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
            if (isNotificationAccessGranted(this)) {
                ContextCompat.startForegroundService(this, Intent(this, KeychainCompanionService::class.java))
            }
        } catch (_: Exception) {}

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentWhite,
                    onPrimary = Color.Black,
                    secondary = AccentPastel,
                    background = BgDeep,
                    surface = Color(0xFF10131C),
                    onBackground = TextPrimary,
                    onSurface = TextPrimary
                )
            ) {
                KeychainStudioApp(onRequestPermissions = { requestRequiredPermissions() })
            }
        }
    }

    private fun requestRequiredPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permLauncher.launch(perms.toTypedArray())
    }
}

private data class FaceSprite(
    val sheet: ImageBitmap,
    val frameH: Int,
    val frameCount: Int
)

private object FaceBitmapCache {
    private val cache = ConcurrentHashMap<String, FaceSprite>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    fun load(ctx: Context, faceName: String): FaceSprite? {
        val key = faceName.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "")
        cache[key]?.let { return it }
        if (key in missing) return null
        val resId = ctx.resources.getIdentifier("face_$key", "drawable", ctx.packageName)
        if (resId == 0) {
            missing.add(key)
            return null
        }
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val bmp = BitmapFactory.decodeResource(ctx.resources, resId, opts)
        if (bmp == null) {
            missing.add(key)
            return null
        }
        val frames = (bmp.height / 64).coerceAtLeast(1)
        val sprite = FaceSprite(
            sheet = bmp.asImageBitmap(),
            frameH = bmp.height / frames,
            frameCount = frames
        )
        cache[key] = sprite
        return sprite
    }
}

private data class AppEntry(val pkg: String, val label: String)

@SuppressLint("QueryPermissionsNeeded")
private fun loadInstalledApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val map = LinkedHashMap<String, String>()
    for ((pkg, label) in KeychainPrefs.PRESET_APPS) {
        map[pkg] = label
    }
    try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == ctx.packageName) continue
            val lbl = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
            map[pkg] = lbl
        }
    } catch (_: Exception) {}
    return map.entries.map { AppEntry(it.key, it.value) }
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
    val enabled = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
    val cn = ComponentName(ctx, KeychainCompanionService::class.java)
    return enabled.contains(cn.flattenToString()) || enabled.contains(cn.flattenToShortString())
}

private fun isBatteryOptimizationIgnored(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

// =============================================================================
//  Clean Pastel Liquid Glass Primitives (Smooth Ambient Orbs, Zero Dots/Lines)
// =============================================================================
@Composable
private fun LiquidGlassBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val infinite = rememberInfiniteTransition(label = "pastelGlassBg")
    val phaseA by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbPhaseA"
    )
    val phaseB by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbPhaseB"
    )

    Box(modifier = modifier.fillMaxSize().background(BgDeep)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Smooth, velvety drifting pastel & soft-white ambient light orbs (no dots, no arcs)
            val orbTopLeft = Offset(w * (0.22f + 0.16f * cos(phaseA)), h * (0.14f + 0.06f * sin(phaseA)))
            val orbMidRight = Offset(w * (0.78f + 0.14f * sin(phaseB)), h * (0.40f + 0.12f * cos(phaseA)))
            val orbBottom = Offset(w * (0.34f + 0.20f * cos(phaseB)), h * (0.84f + 0.08f * sin(phaseB)))

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x2EB4C5FF), Color(0x0CB4C5FF), Color.Transparent),
                    center = orbTopLeft,
                    radius = w * 0.85f
                ),
                center = orbTopLeft,
                radius = w * 0.85f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x24C9B8FF), Color(0x08C9B8FF), Color.Transparent),
                    center = orbMidRight,
                    radius = w * 0.80f
                ),
                center = orbMidRight,
                radius = w * 0.80f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x20A5D8FF), Color.Transparent),
                    center = orbBottom,
                    radius = w * 0.78f
                ),
                center = orbBottom,
                radius = w * 0.78f
            )
        }
        content()
    }
}

@Composable
private fun SectionHeader(
    title: String,
    trailing: String? = null,
    trailingColor: Color = TextMuted
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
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
private fun GlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    padding: Dp = 16.dp,
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (accentBorder != null) {
        Brush.verticalGradient(listOf(accentBorder.copy(alpha = 0.55f), accentBorder.copy(alpha = 0.14f)))
    } else {
        Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderBottom))
    }
    val fillBrush = Brush.verticalGradient(listOf(GlassSurfaceElevated, GlassSurface))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fillBrush)
            .border(1.dp, borderBrush, shape)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(padding),
            content = content
        )
    }
}

@Composable
private fun GlassSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val count = options.size.coerceAtLeast(1)
    val safeSelected = selectedIndex.coerceIn(0, count - 1)
    val animatedPos by animateFloatAsState(
        targetValue = safeSelected.toFloat(),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
        label = "segSliderPos"
    )
    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(Color(0x6610131C))
            .border(1.dp, Color(0x24FFFFFF), shape)
            .padding(3.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val slotWidth = maxWidth / count
            val slotPx = constraints.maxWidth.toFloat() / count.toFloat()
            val travel = abs(animatedPos - safeSelected.toFloat())
            val stretchX = (travel * 0.20f).coerceAtMost(0.24f)
            val squashY = (travel * 0.07f).coerceAtMost(0.08f)
            val pillShape = RoundedCornerShape(999.dp)

            Box(
                modifier = Modifier
                    .offset { IntOffset((animatedPos * slotPx).roundToInt(), 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = 1f + stretchX
                        scaleY = 1f - squashY
                    }
                    .clip(pillShape)
                    .background(Brush.verticalGradient(listOf(AccentPastel, Color(0xFF9EB2F5))))
            )

            Row(modifier = Modifier.fillMaxSize()) {
                options.forEachIndexed { idx, label ->
                    val selected = idx == safeSelected
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color(0xFF0A0D16) else TextSecondary,
                        animationSpec = tween(180),
                        label = "segText$idx"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = enabled
                            ) {
                                if (idx != safeSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(idx)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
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
                checkedThumbColor = Color(0xFF0A0D16),
                checkedTrackColor = AccentPastel,
                uncheckedThumbColor = Color(0xFFA0A6B8),
                uncheckedTrackColor = Color(0x24FFFFFF),
                uncheckedBorderColor = Color(0x36FFFFFF)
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 550f),
        label = "btnPressScale"
    )
    val shape = RoundedCornerShape(999.dp)
    val scaledMod = modifier
        .heightIn(min = 48.dp)
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }

    if (primary || destructive) {
        val bg = if (destructive) AccentDestructive.copy(alpha = 0.20f) else AccentPastel
        val fg = if (destructive) AccentDestructive else Color(0xFF090C14)
        Button(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = shape,
            border = if (destructive) BorderStroke(1.dp, AccentDestructive.copy(alpha = 0.45f)) else null,
            colors = ButtonDefaults.buttonColors(
                containerColor = bg,
                contentColor = fg,
                disabledContainerColor = bg.copy(alpha = 0.22f),
                disabledContentColor = fg.copy(alpha = 0.45f)
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = scaledMod
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = shape,
            border = BorderStroke(1.dp, if (enabled) Color(0x28FFFFFF) else Color(0x12FFFFFF)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0x14FFFFFF),
                contentColor = TextPrimary,
                disabledContainerColor = Color(0x08FFFFFF),
                disabledContentColor = TextMuted
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = scaledMod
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
//  Root App Shell + Peak Liquid Glass Tap-or-Drag Floating Dock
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

                // Fluid directional spring slide + scale + fade tab transitions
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
                        3 -> AlertsTab(isConnected = isConnected, notifAccessOk = notifAccessOk)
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
        ConnectionState.PAIRING -> "Enter PIN"
        ConnectionState.CONNECTING -> "Connecting"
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
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xFFF6F6F2))
                        .padding(2.dp),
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
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0x1CFFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = AccentPastel, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(11.dp))
            Column {
                Text(
                    text = "Keychain Studio",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "sac.builds",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        // Clean connection pill — zero green/red dots
        val pillShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clip(pillShape)
                .background(if (isConnected) AccentPastel.copy(alpha = 0.16f) else Color(0x18FFFFFF))
                .border(
                    1.dp,
                    if (isConnected) AccentPastel.copy(alpha = 0.50f) else Color(0x2AFFFFFF),
                    pillShape
                )
                .clickable { onOpenPair() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                contentDescription = null,
                tint = if (isConnected) AccentPastel else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = pillLabel,
                color = if (isConnected) AccentPastel else TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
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
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        "Home" to Icons.Rounded.Home,
        "Faces" to Icons.Rounded.Face,
        "Canvas" to Icons.Rounded.Brush,
        "Alerts" to Icons.Rounded.Notifications,
        "Config" to Icons.Rounded.Tune
    )
    val count = items.size
    var isDragging by remember { mutableStateOf(false) }
    var dragPosFloat by remember { mutableStateOf(selectedTab.toFloat()) }

    val targetPos = if (isDragging) dragPosFloat else selectedTab.toFloat()
    val animatedPos by animateFloatAsState(
        targetValue = targetPos,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 0.85f, stiffness = 1300f)
        } else {
            spring(dampingRatio = 0.58f, stiffness = 320f)
        },
        label = "dockLiquidPos"
    )
    val dragSwell by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "dockDragSwell"
    )

    val glintAnim = remember { Animatable(1f) }
    LaunchedEffect(selectedTab) {
        glintAnim.snapTo(0f)
        glintAnim.animateTo(1f, animationSpec = tween(520, easing = LinearEasing))
    }

    val dockShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(dockShape)
            .background(Brush.verticalGradient(listOf(Color(0xD4171B26), Color(0xEB0B0D14))))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x4DFFFFFF), Color(0x16FFFFFF))), dockShape)
            .padding(6.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(count) {
                    val totalPx = size.width.toFloat().coerceAtLeast(1f)
                    val slotPx = totalPx / count.toFloat()
                    detectHorizontalDragGestures(
                        onDragStart = { start ->
                            isDragging = true
                            val pos = ((start.x - slotPx * 0.5f) / slotPx).coerceIn(0f, (count - 1).toFloat())
                            dragPosFloat = pos
                            val idx = pos.roundToInt().coerceIn(0, count - 1)
                            if (idx != selectedTab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val nextPos = (dragPosFloat + dragAmount / slotPx).coerceIn(0f, (count - 1).toFloat())
                            dragPosFloat = nextPos
                            val idx = nextPos.roundToInt().coerceIn(0, count - 1)
                            if (idx != selectedTab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    )
                }
        ) {
            val slotWidth = maxWidth / count
            val slotPx = constraints.maxWidth.toFloat() / count.toFloat()
            val travel = abs(animatedPos - selectedTab.toFloat())
            val stretchX = (travel * 0.26f).coerceAtMost(0.30f) + dragSwell * 0.08f
            val stretchY = dragSwell * 0.08f - (travel * 0.07f).coerceAtMost(0.08f)
            val pillShape = RoundedCornerShape(999.dp)

            // Soft pastel glow trailing beneath the morphing liquid-glass capsule
            Box(
                modifier = Modifier
                    .offset { IntOffset((animatedPos * slotPx).roundToInt(), 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = 1.20f + stretchX
                        scaleY = 1.18f
                        alpha = (0.26f + travel * 0.36f + dragSwell * 0.22f).coerceAtMost(0.70f)
                    }
                    .clip(pillShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(AccentPastel.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
            )

            // Refractive liquid-glass pill with velocity stretch + specular sweep
            Box(
                modifier = Modifier
                    .offset { IntOffset((animatedPos * slotPx).roundToInt(), 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = 1f + stretchX
                        scaleY = 1f + stretchY
                    }
                    .clip(pillShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFFD5E0FF), AccentPastel, Color(0xFF9FB4F5))
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(listOf(Color(0xDDFFFFFF), Color(0x44FFFFFF))),
                        shape = pillShape
                    )
            ) {
                val g = glintAnim.value
                if (g < 0.99f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sx = size.width * (-0.4f + g * 1.8f)
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, Color(0xAAFFFFFF), Color.Transparent),
                                start = Offset(sx - size.width * 0.35f, 0f),
                                end = Offset(sx + size.width * 0.35f, size.height)
                            )
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                items.forEachIndexed { idx, (label, icon) ->
                    val proximity = (1f - abs(animatedPos - idx.toFloat())).coerceIn(0f, 1f)
                    val selected = idx == selectedTab
                    val contentColor by animateColorAsState(
                        targetValue = if (proximity > 0.5f) Color(0xFF0A0D16) else TextMuted,
                        animationSpec = tween(160),
                        label = "dockColor$idx"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = 0.94f + proximity * 0.20f,
                        animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f),
                        label = "dockScale$idx"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (idx != selectedTab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(idx)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = contentColor,
                            modifier = Modifier
                                .size(21.dp)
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
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
//  TAB 0: HOME (Clean Open Layout — Glass Focal Panels Only Where Useful)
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
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. Live Dual-OLED Hardware Preview (Hero focal showcase)
        DualOledPreviewSection(kState = kState, isConnected = isConnected)

        // 2. Disconnected Banner (inline translucent strip, no heavy frame)
        if (!isConnected) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AccentPastel.copy(alpha = 0.10f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (connState == ConnectionState.PAIRING) "Enter 6-digit PIN" else "Keychain not connected",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = bleError ?: "Power on your keychain nearby to sync faces, lyrics and alerts.",
                        color = if (bleError != null) AccentDestructive else TextSecondary,
                        fontSize = 12.sp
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

        // 3. One-Time Setup Checklist (open layout, auto-hides once complete)
        if (!blePermOk || !notifAccessOk || !batteryOk) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Quick setup")
                Text(
                    "Allow these once so live Spotify/YT Music lyrics and alerts stay active in your pocket.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
                if (!blePermOk) {
                    GlassActionButton(
                        text = "1. Allow Bluetooth Access",
                        primary = true,
                        icon = Icons.Rounded.Bluetooth,
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth()
                    )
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

        // 4. Now Playing & Live Lyrics (single cohesive frosted glass focal panel)
        GlassPanel {
            val eqInf = rememberInfiniteTransition(label = "musicEq")
            val eqPhase by eqInf.animateFloat(
                initialValue = 0f,
                targetValue = (2.0 * PI).toFloat(),
                animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
                label = "eqPhase"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeader(
                        title = "Now playing",
                        trailing = when {
                            !kState.musicPlaying -> "Idle"
                            kState.musicPaused -> "Paused"
                            kState.hasSynced -> "Synced"
                            kState.hasLyrics -> "Lyrics"
                            else -> "Playing"
                        },
                        trailingColor = if (kState.musicPlaying && !kState.musicPaused) AccentPastel else TextMuted
                    )
                }
                if (kState.musicPlaying && !kState.musicPaused) {
                    Spacer(Modifier.width(8.dp))
                    Canvas(modifier = Modifier.width(20.dp).height(14.dp)) {
                        val barW = size.width / 7f
                        for (i in 0 until 4) {
                            val amp = (0.30f + 0.70f * abs(sin(eqPhase + i * 0.95f)))
                            val bh = size.height * amp
                            drawRoundRect(
                                color = AccentPastel,
                                topLeft = Offset(i * barW * 1.9f, size.height - bh),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(barW, barW)
                            )
                        }
                    }
                }
            }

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
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x7A04060B))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = kState.liveLyric,
                    color = AccentWhite,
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
                Text(secStr, color = AccentPastel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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

        // 5. Quick Actions (open frameless section)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = "Quick actions")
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
            Text(
                text = "Peek on right OLED (5s)",
                color = TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp)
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
//  LIVE DUAL-OLED HARDWARE PREVIEW (Pixel-Aligned, Clean Framing)
// =============================================================================
@Composable
private fun DualOledPreviewSection(kState: KeychainState, isConnected: Boolean) {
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

    GlassPanel(padding = 14.dp) {
        SectionHeader(
            title = "Dual OLED preview",
            trailing = if (isConnected) "Live" else "Preview",
            trailingColor = if (isConnected) AccentPastel else TextMuted
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            SingleOledPanel(
                label = "Left · ${KeychainProtocol.screenModeLabel(kState.modeL)}",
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
                label = "Right · ${KeychainProtocol.screenModeLabel(kState.modeR)}",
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
    val shape = RoundedCornerShape(14.dp)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, Color(0x2EFFFFFF), shape),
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
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = kState.trackTitle,
                            color = TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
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
                    Text(timeStr, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                4 -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(kState.city.uppercase(Locale.US), color = TextMuted, fontSize = 10.sp)
                        Text("${kState.tempC.roundToInt()}\u00B0C", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                5 -> {
                    Text("BLE Pair", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                    Text("Off", color = Color(0xFF4A4E5A), fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = TextMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// =============================================================================
//  REAL ANIMATED OLED SPRITE STRIPS (Exact Centered 2:1 Alignment)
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
            val srcW = sprite.sheet.width.toFloat().coerceAtLeast(1f)
            val srcH = sprite.frameH.toFloat().coerceAtLeast(1f)
            val scale = minOf(size.width / srcW, size.height / srcH)
            val drawW = (srcW * scale).roundToInt().coerceAtLeast(1)
            val drawH = (srcH * scale).roundToInt().coerceAtLeast(1)
            val dstX = ((size.width - drawW) / 2f).roundToInt()
            val dstY = ((size.height - drawH) / 2f).roundToInt()
            drawImage(
                image = sprite.sheet,
                srcOffset = IntOffset(0, frameIdx * sprite.frameH),
                srcSize = IntSize(sprite.sheet.width, sprite.frameH),
                dstOffset = IntOffset(dstX, dstY),
                dstSize = IntSize(drawW, drawH),
                colorFilter = ColorFilter.tint(fg),
                filterQuality = FilterQuality.None
            )
        }
        return
    }

    // Procedural animated Meteor Shower (or crisp centered OLED eye fallback)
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
                Triple(0.32f, 0.05f, 0.24f),
                Triple(0.64f, 0.38f, 0.28f),
                Triple(0.90f, 0.70f, 0.22f)
            )
            meteors.forEach { (startX, offset, len) ->
                val t = (phase + offset) % 1f
                val headX = w * (startX - t * 0.44f)
                val headY = h * (0.12f + t * 0.76f)
                val tailX = headX + w * len * 0.52f
                val tailY = headY - h * len * 0.88f
                val p0 = Offset(headX, headY)
                val p1 = Offset(tailX, tailY)
                drawLine(
                    brush = Brush.linearGradient(listOf(fg, fg.copy(alpha = 0.35f), Color.Transparent), p0, p1),
                    start = p0,
                    end = p1,
                    strokeWidth = strokeW * 0.90f,
                    cap = StrokeCap.Round
                )
                drawCircle(glow, h * 0.08f, p0)
                drawCircle(fg, h * 0.04f, p0)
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
//  TAB 1: FACES (Open Controls + Crisp Aligned 2:1 OLED Preview Tiles)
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

        Spacer(Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                val haptic = LocalHapticFeedback.current
                val tileInteraction = remember { MutableInteractionSource() }
                val tilePressed by tileInteraction.collectIsPressedAsState()
                val tileScale by animateFloatAsState(
                    targetValue = if (tilePressed) 0.95f else 1f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
                    label = "faceTileScale$idx"
                )
                val oledShape = RoundedCornerShape(16.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isConnected) 1f else 0.55f)
                        .graphicsLayer {
                            scaleX = tileScale
                            scaleY = tileScale
                        }
                        .clickable(
                            interactionSource = tileInteraction,
                            indication = null,
                            enabled = isConnected
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            KeychainBleManager.sendCommand("H,0")
                            when (targetIdx) {
                                1 -> KeychainBleManager.sendCommand("FL,$idx")
                                2 -> KeychainBleManager.sendCommand("FR,$idx")
                                else -> KeychainBleManager.sendCommand("FB,$idx")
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
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) AccentPastel else Color(0x28FFFFFF),
                                shape = oledShape
                            )
                    ) {
                        FaceOledArtwork(
                            faceName = name,
                            inverted = kState.invFace,
                            animTick = animTick,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = name.replace("_", " "),
                            color = if (isSelected) AccentPastel else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (badge.isNotEmpty()) {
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
//  TAB 2: CANVAS (Clean Focal Pixel Pad + Open Frameless Tools Below)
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
            .padding(horizontal = 18.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(title = "Pixel canvas", trailing = "128 \u00D7 64")

            val padShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(padShape)
                    .background(Color.Black)
                    .border(1.5.dp, AccentPastel.copy(alpha = 0.45f), padShape)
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

            GlassSegmentedControl(
                options = listOf("Brush", "Eraser"),
                selectedIndex = toolIdx,
                onSelect = { toolIdx = it }
            )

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

        // Open Text Stamp section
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
//  TAB 3: ALERTS (Open Privacy Controls + Frameless Searchable App List)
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
            .padding(horizontal = 18.dp)
    ) {
        SectionHeader(title = "Privacy & alerts", trailing = "${allowedApps.size} active", trailingColor = AccentPastel)
        Spacer(Modifier.height(6.dp))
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
            subtitle = "Skip mirroring alerts while you are using your phone",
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

        if (!notifAccessOk) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AccentDestructive.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Notification access is off", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                GlassActionButton(
                    text = "Enable",
                    primary = true,
                    onClick = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                )
            }
        }

        Spacer(Modifier.height(14.dp))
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
                focusedBorderColor = AccentPastel,
                unfocusedBorderColor = Color(0x24FFFFFF),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = GlassSurface,
                unfocusedContainerColor = GlassSurface,
                cursorColor = AccentPastel
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(bottom = 112.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.pkg }) { app ->
                val checked = app.pkg in allowedApps
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (checked) AccentPastel.copy(alpha = 0.08f) else Color.Transparent)
                        .clickable {
                            val next = !checked
                            KeychainPrefs.setAppAllowed(ctx, app.pkg, next)
                            allowedApps = KeychainPrefs.getAllowedApps(ctx)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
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
                            checkedThumbColor = Color(0xFF0A0D16),
                            checkedTrackColor = AccentPastel,
                            uncheckedThumbColor = Color(0xFFA0A6B8),
                            uncheckedTrackColor = Color(0x24FFFFFF),
                            uncheckedBorderColor = Color(0x36FFFFFF)
                        )
                    )
                }
            }
        }
    }
}

// =============================================================================
//  TAB 4: CONFIG (Open Airy Settings — No Card Stack, No Stray Lines)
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
            .padding(horizontal = 18.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        // 1. Dual OLED Display Settings
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeader(title = "Dual OLED display")
                }
                GlassActionButton(
                    text = "Swap",
                    enabled = isConnected,
                    icon = Icons.Rounded.SwapHoriz,
                    onClick = { KeychainBleManager.sendCommand("SWP") }
                )
            }
            Text("Left OLED screen", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            ModeChipRow(
                modes = screenModes,
                selected = kState.modeL,
                enabled = isConnected,
                onSelect = { KeychainBleManager.sendCommand("ML,$it") }
            )
            Spacer(Modifier.height(2.dp))
            Text("Right OLED screen", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            ModeChipRow(
                modes = screenModes,
                selected = kState.modeR,
                enabled = isConnected,
                onSelect = { KeychainBleManager.sendCommand("MR,$it") }
            )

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
                        thumbColor = AccentWhite,
                        activeTrackColor = AccentPastel,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${(briDraft / 2.55f).roundToInt()}%", color = AccentPastel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "Clock & weather")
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                        thumbColor = AccentWhite,
                        activeTrackColor = AccentPastel,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text("${scrollDraft.roundToInt()}", color = AccentPastel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            Text("Weather city", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = cityText,
                    onValueChange = { cityText = it.take(24) },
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

        // 3. Tools: Timer & Stopwatch (single glass focal panel for live readouts)
        GlassPanel {
            SectionHeader(title = "Tools")
            Spacer(Modifier.height(12.dp))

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
                    text = if (kState.tmAlarm) "Done" else tmFormatted,
                    color = if (kState.tmAlarm) AccentDestructive else AccentPastel,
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

            Spacer(Modifier.height(18.dp))

            val swSec = kState.swMs / 1000L
            val swStr = "%02d:%02d.%d".format(swSec / 60, swSec % 60, (kState.swMs / 100L) % 10L)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stopwatch", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(swStr, color = AccentPastel, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "Power & battery")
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
                        thumbColor = AccentWhite,
                        activeTrackColor = AccentPastel,
                        inactiveTrackColor = Color(0x28FFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (idleDraft.roundToInt() == 0) "Never" else "${idleDraft.roundToInt()}m",
                    color = AccentPastel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (!batteryOk) {
                GlassActionButton(
                    text = "Allow unrestricted background usage",
                    icon = Icons.Rounded.BatteryChargingFull,
                    onClick = { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            GlassActionButton(
                text = "Put keychain to deep sleep",
                destructive = true,
                enabled = isConnected,
                onClick = { confirmSleep = true },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 5. Collapsible Advanced Diagnostics (open frameless row)
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionHeader(title = "Advanced")
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TextMuted
                )
            }
            AnimatedVisibility(visible = showAdvanced) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text("Latest event: $logLine", color = TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("Keychain Studio v1.4.5", color = TextMuted, fontSize = 12.sp)
                }
            }
        }
    }

    if (confirmSleep) {
        AlertDialog(
            onDismissRequest = { confirmSleep = false },
            containerColor = Color(0xFF10131C),
            title = { Text("Put keychain to sleep?", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = { Text("Both OLEDs and Bluetooth will turn off until you press button D2 on the keychain.", color = TextSecondary) },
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
                            .background(if (active) AccentPastel else Color(0x14FFFFFF))
                            .border(1.dp, if (active) AccentPastel else Color(0x22FFFFFF), shape)
                            .clickable(enabled = enabled) { onSelect(id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            color = if (active) Color(0xFF0A0D16) else TextSecondary,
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
        containerColor = Color(0xFF10131C),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (connState == ConnectionState.CONNECTED) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = AccentPastel
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (connState == ConnectionState.CONNECTED) kState.deviceName else "Pair keychain",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (connState == ConnectionState.CONNECTED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentPastel, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Encrypted Bluetooth connection active", color = AccentPastel, fontSize = 13.sp)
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
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = AccentDestructive, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(bleError, color = AccentDestructive, fontSize = 12.sp)
                        }
                    }
                    if (connState == ConnectionState.PAIRING) {
                        Text(
                            "Waiting for 6-digit PIN...",
                            color = AccentPastel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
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
                                dev.rssi >= -65 -> "Strong signal"
                                dev.rssi >= -80 -> "Good signal"
                                else -> "Nearby"
                            }
                            val itemShape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(itemShape)
                                    .background(Color(0x16FFFFFF))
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
                                    Text(sigLabel, color = TextMuted, fontSize = 12.sp)
                                }
                                Text("Pair", color = AccentPastel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (connState != ConnectionState.CONNECTED) {
                TextButton(onClick = { KeychainBleManager.startScan() }) {
                    Text("Scan again", color = AccentPastel, fontWeight = FontWeight.SemiBold)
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
            containerColor = Color(0xFF10131C),
            title = { Text("Forget this keychain?", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = { Text("This clears the encrypted bond on both your phone and keychain. You will enter a new 6-digit PIN next time.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    KeychainBleManager.disconnect(forget = true)
                    onDismiss()
                }) { Text("Forget", color = AccentDestructive, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}
