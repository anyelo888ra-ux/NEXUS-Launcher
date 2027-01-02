package com.example.nexus.lockscreen

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.MediaStore
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.LockScreenClockStyle
import com.example.nexus.wallpaper.WallpaperManagerHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Helper de hash local con salt aleatorio + comparación en tiempo constante
 * para el PIN opcional de la pantalla de bloqueo NEXUS.
 */
object LockPinCodec {
    private val random = SecureRandom()

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
        return digest.digest(input).joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, salt: String, expectedHash: String): Boolean {
        if (pin.length != 4 || !pin.all { it.isDigit() }) return false
        if (salt.isBlank() || expectedHash.isBlank()) return false
        val actual = hashPin(pin, salt).toByteArray(Charsets.UTF_8)
        val expected = expectedHash.lowercase(Locale.US).toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actual, expected)
    }
}

enum class LockQuickDestination {
    CAMERA,
    STORE,
    AI,
    SETTINGS
}

private data class DevicePulseSnapshot(
    val batteryPct: Int,
    val isCharging: Boolean,
    val networkLabel: String,
    val hasNetwork: Boolean,
    val ramUsedPct: Int,
    val androidRelease: String
)

private fun readDevicePulse(context: Context): DevicePulseSnapshot {
    val batteryIntent = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val pct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else -1
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL

    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
    val (netLabel, hasNet) = when {
        caps == null -> "Offline" to false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi" to true
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet" to true
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Datos" to true
        else -> "Red activa" to true
    }

    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val ramPct = if (memInfo.totalMem > 0L) {
        (((memInfo.totalMem - memInfo.availMem).toDouble() / memInfo.totalMem.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    } else -1

    return DevicePulseSnapshot(
        batteryPct = pct,
        isCharging = charging,
        networkLabel = netLabel,
        hasNetwork = hasNet,
        ramUsedPct = ramPct,
        androidRelease = Build.VERSION.RELEASE ?: "?"
    )
}

@Composable
fun NexusLockScreen(
    settings: LauncherSettings,
    wallpaperBitmap: Bitmap?,
    onUnlock: () -> Unit,
    onUnlockToDestination: (LockQuickDestination) -> Unit,
    onVerifyPin: (String) -> Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val hasPin = settings.lockScreenPinHash.isNotBlank() && settings.lockScreenPinSalt.isNotBlank()
    var showPinPad by remember(hasPin) { mutableStateOf(false) }
    var enteredPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var pendingDestination by remember { mutableStateOf<LockQuickDestination?>(null) }

    val dragOffsetY = remember { Animatable(0f) }
    val shakeOffsetX = remember { Animatable(0f) }

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var pulse by remember { mutableStateOf(readDevicePulse(context)) }

    LaunchedEffect(Unit) {
        var ticks = 0
        while (true) {
            nowMs = System.currentTimeMillis()
            if (ticks % 10 == 0) {
                pulse = readDevicePulse(context)
            }
            ticks++
            delay(1_000L)
        }
    }

    val preset = remember(settings.selectedPresetId) {
        WallpaperManagerHelper.presetById(settings.selectedPresetId)
    }

    val accent = MaterialTheme.colorScheme.primary
    val secondaryAccent = MaterialTheme.colorScheme.secondary

    // Breathing ambient glow (honors reducedAnimations)
    val glowPulse = if (!settings.reducedAnimations && !settings.lightweightMode) {
        val infiniteTransition = rememberInfiniteTransition(label = "lock_ambient_glow")
        val value by infiniteTransition.animateFloat(
            initialValue = 0.22f,
            targetValue = 0.42f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4_200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lock_glow_alpha"
        )
        value
    } else {
        0.26f
    }

    val chevronFloat = if (!settings.reducedAnimations) {
        val infiniteTransition = rememberInfiniteTransition(label = "lock_chevron")
        val offset by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = -8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lock_chevron_offset"
        )
        offset
    } else {
        0f
    }

    fun triggerUnlock(destination: LockQuickDestination? = null) {
        if (hasPin) {
            pendingDestination = destination
            showPinPad = true
            pinError = false
            enteredPin = ""
        } else {
            if (destination != null) onUnlockToDestination(destination) else onUnlock()
        }
    }

    fun submitDigit(digit: String) {
        if (enteredPin.length >= 4) return
        pinError = false
        val next = enteredPin + digit
        enteredPin = next
        if (next.length == 4) {
            if (onVerifyPin(next)) {
                val dest = pendingDestination
                pendingDestination = null
                enteredPin = ""
                showPinPad = false
                if (dest != null) onUnlockToDestination(dest) else onUnlock()
            } else {
                pinError = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    val sequence = listOf(-18f, 18f, -12f, 12f, -6f, 0f)
                    for (x in sequence) {
                        shakeOffsetX.animateTo(x, tween(45))
                    }
                    delay(180L)
                    enteredPin = ""
                }
            }
        }
    }

    val dragProgress = ((-dragOffsetY.value) / 260f).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF060A12))
            .testTag("lock_screen_root")
            .pointerInput(hasPin, showPinPad) {
                if (!showPinPad) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (dragOffsetY.value < -150f) {
                                    dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                    triggerUnlock(null)
                                } else {
                                    dragOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragOffsetY.animateTo(0f, spring()) }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch {
                                val next = (dragOffsetY.value + dragAmount).coerceIn(-360f, 24f)
                                dragOffsetY.snapTo(next)
                            }
                        }
                    )
                }
            }
    ) {
        val isLandscapeWide = maxWidth >= 600.dp && maxWidth > maxHeight

        // Background wallpaper layer
        val bmp = remember(wallpaperBitmap) { wallpaperBitmap?.asImageBitmap() }
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = (settings.wallpaperZoom.coerceIn(1f, 2.2f)) + (dragProgress * 0.04f)
                        scaleX = s
                        scaleY = s
                        translationX = settings.wallpaperOffsetX
                        translationY = settings.wallpaperOffsetY
                    }
            )
        } else {
            Image(
                painter = painterResource(id = preset.drawableRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Rich atmospheric obsidian scrim + breathing accent aura
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF050811).copy(alpha = 0.66f),
                            Color(0xFF070D1A).copy(alpha = if (showPinPad) 0.84f else 0.48f),
                            Color(0xFF050811).copy(alpha = 0.86f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = glowPulse),
                            secondaryAccent.copy(alpha = glowPulse * 0.35f),
                            Color.Transparent
                        ),
                        radius = if (isLandscapeWide) 1100f else 900f
                    )
                )
        )

        // Foreground layout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isLandscapeWide) 36.dp else 20.dp, vertical = 14.dp)
                .offset { IntOffset(0, (dragOffsetY.value * 0.42f).roundToInt()) }
                .alpha(1f - dragProgress * 0.32f)
        ) {
            // Top bar: brand pill + live device pulse chips
            TopLockStatusRow(
                pulse = pulse,
                showPulse = settings.lockScreenShowDevicePulse,
                hasPin = hasPin,
                accent = accent
            )

            // Center hero area: clock + optional PIN pad
            if (isLandscapeWide && showPinPad) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                ) {
                    LockClockBlock(
                        nowMs = nowMs,
                        style = settings.lockScreenClockStyle,
                        use24Hour = settings.use24HourClock,
                        ownerText = settings.lockScreenOwnerText,
                        accent = accent,
                        compact = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                    LockPinPad(
                        enteredLength = enteredPin.length,
                        pinError = pinError,
                        shakeOffsetX = shakeOffsetX.value,
                        accent = accent,
                        compact = true,
                        onDigit = ::submitDigit,
                        onClear = {
                            enteredPin = ""
                            pinError = false
                        },
                        onBackspace = {
                            if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                            pinError = false
                        },
                        onCancel = {
                            showPinPad = false
                            enteredPin = ""
                            pinError = false
                            pendingDestination = null
                        }
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AnimatedContent(
                        targetState = showPinPad,
                        transitionSpec = {
                            (fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.94f)) togetherWith
                                (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f))
                        },
                        label = "lock_center_transition"
                    ) { pinVisible ->
                        if (pinVisible) {
                            LockPinPad(
                                enteredLength = enteredPin.length,
                                pinError = pinError,
                                shakeOffsetX = shakeOffsetX.value,
                                accent = accent,
                                compact = isLandscapeWide,
                                onDigit = ::submitDigit,
                                onClear = {
                                    enteredPin = ""
                                    pinError = false
                                },
                                onBackspace = {
                                    if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                    pinError = false
                                },
                                onCancel = {
                                    showPinPad = false
                                    enteredPin = ""
                                    pinError = false
                                    pendingDestination = null
                                }
                            )
                        } else {
                            LockClockBlock(
                                nowMs = nowMs,
                                style = settings.lockScreenClockStyle,
                                use24Hour = settings.use24HourClock,
                                ownerText = settings.lockScreenOwnerText,
                                accent = accent,
                                compact = isLandscapeWide
                            )
                        }
                    }
                }
            }

            // Bottom unlock pill + quick actions
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!showPinPad) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.offset(y = chevronFloat.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .height(50.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { triggerUnlock(null) }
                            .testTag("lock_screen_unlock_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Icon(
                                imageVector = if (hasPin) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (hasPin) "Desliza o pulsa para introducir PIN" else "Desliza o pulsa para desbloquear",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }

                if (settings.lockScreenShowQuickActions) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        QuickActionButton(
                            icon = Icons.Rounded.CameraAlt,
                            label = "Cámara",
                            tag = "lock_quick_camera",
                            onClick = { triggerUnlock(LockQuickDestination.CAMERA) }
                        )
                        QuickActionButton(
                            icon = Icons.Rounded.Storefront,
                            label = "Store",
                            tag = "lock_quick_store",
                            onClick = { triggerUnlock(LockQuickDestination.STORE) }
                        )
                        QuickActionButton(
                            icon = Icons.Rounded.AutoAwesome,
                            label = "NEXUS AI",
                            tag = "lock_quick_ai",
                            onClick = { triggerUnlock(LockQuickDestination.AI) }
                        )
                        QuickActionButton(
                            icon = Icons.Rounded.Settings,
                            label = "Ajustes",
                            tag = "lock_quick_settings",
                            onClick = { triggerUnlock(LockQuickDestination.SETTINGS) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopLockStatusRow(
    pulse: DevicePulseSnapshot,
    showPulse: Boolean,
    hasPin: Boolean,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 1040.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.34f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasPin) "NEXUS Lock · PIN" else "NEXUS Lock",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Android ${pulse.androidRelease}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }

        if (showPulse) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulseChip(
                    icon = if (pulse.hasNetwork) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                    text = pulse.networkLabel,
                    tint = if (pulse.hasNetwork) accent else Color(0xFFF87171)
                )
                if (pulse.ramUsedPct >= 0) {
                    PulseChip(
                        icon = Icons.Rounded.Memory,
                        text = "${pulse.ramUsedPct}% RAM",
                        tint = Color.White.copy(alpha = 0.9f)
                    )
                }
                if (pulse.batteryPct >= 0) {
                    PulseChip(
                        icon = if (pulse.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                        text = "${pulse.batteryPct}%",
                        tint = if (pulse.isCharging) Color(0xFF34D399) else Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PulseChip(icon: ImageVector, text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.34f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

@Composable
private fun LockClockBlock(
    nowMs: Long,
    style: LockScreenClockStyle,
    use24Hour: Boolean,
    ownerText: String,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val dateObj = remember(nowMs / 1000L) { Date(nowMs) }
    val locale = remember { Locale("es", "ES") }
    val hourStr = remember(dateObj, use24Hour) {
        SimpleDateFormat(if (use24Hour) "HH" else "hh", locale).format(dateObj)
    }
    val minStr = remember(dateObj) { SimpleDateFormat("mm", locale).format(dateObj) }
    val secStr = remember(dateObj) { SimpleDateFormat("ss", locale).format(dateObj) }
    val amPmStr = remember(dateObj, use24Hour) {
        if (use24Hour) "" else SimpleDateFormat("a", locale).format(dateObj).uppercase(locale)
    }
    val dateLabel = remember(dateObj) {
        SimpleDateFormat("EEEE, d 'de' MMMM", locale).format(dateObj)
            .replaceFirstChar { it.titlecase(locale) }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 8.dp)
    ) {
        when (style) {
            LockScreenClockStyle.GLASS_DISPLAY -> {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 32.dp else 36.dp,
                            vertical = if (compact) 22.dp else 28.dp
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "$hourStr:$minStr",
                                fontSize = if (compact) 76.sp else 84.sp,
                                lineHeight = if (compact) 78.sp else 86.sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-2).sp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(
                                horizontalAlignment = Alignment.Start,
                                modifier = Modifier.padding(bottom = 12.dp)
                            ) {
                                Text(
                                    text = secStr,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace,
                                    color = accent
                                )
                                if (amPmStr.isNotEmpty()) {
                                    Text(
                                        text = amPmStr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }

            LockScreenClockStyle.STACKED_VERTICAL -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = hourStr,
                        fontSize = if (compact) 84.sp else 104.sp,
                        lineHeight = if (compact) 84.sp else 100.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        color = Color.White
                    )
                    HorizontalDivider(
                        thickness = 2.dp,
                        color = accent.copy(alpha = 0.75f),
                        modifier = Modifier
                            .width(84.dp)
                            .padding(vertical = 4.dp)
                    )
                    Text(
                        text = minStr,
                        fontSize = if (compact) 84.sp else 104.sp,
                        lineHeight = if (compact) 84.sp else 100.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 2.sp,
                        color = accent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (amPmStr.isNotEmpty()) "$dateLabel · $amPmStr" else dateLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.86f)
                    )
                }
            }

            LockScreenClockStyle.CYBER_MONO -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF040812).copy(alpha = 0.76f),
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp)
                    ) {
                        Text(
                            text = "SYSTEM // TIME SYNC",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 2.sp
                            ),
                            color = accent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "$hourStr:$minStr:$secStr",
                            fontSize = if (compact) 52.sp else 58.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 2.sp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = dateLabel.uppercase(locale),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.2.sp
                            ),
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }
            }
        }

        if (ownerText.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.34f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Text(
                    text = ownerText.trim(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun LockPinPad(
    enteredLength: Int,
    pinError: Boolean,
    shakeOffsetX: Float,
    accent: Color,
    compact: Boolean,
    onDigit: (String) -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
    onCancel: () -> Unit
) {
    val btnSize = if (compact) 56.dp else 66.dp
    val spacing = if (compact) 10.dp else 14.dp

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF0A1222).copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier
            .offset { IntOffset(shakeOffsetX.roundToInt(), 0) }
            .testTag("lock_pin_pad")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = if (compact) 18.dp else 24.dp)
        ) {
            Text(
                text = if (pinError) "PIN incorrecto. Intenta de nuevo" else "Introduce tu PIN de 4 dígitos",
                style = MaterialTheme.typography.labelLarge,
                color = if (pinError) Color(0xFFF87171) else Color.White
            )

            // PIN indicator dots
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(4) { index ->
                    val filled = index < enteredLength
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .scale(if (filled) 1.15f else 1f)
                            .clip(CircleShape)
                            .background(
                                when {
                                    pinError && filled -> Color(0xFFF87171)
                                    filled -> accent
                                    else -> Color.Transparent
                                }
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (pinError) Color(0xFFF87171) else if (filled) accent else Color.White.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                    )
                }
            }

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    row.forEach { digit ->
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .size(btnSize)
                                .clip(CircleShape)
                                .clickable { onDigit(digit) }
                                .testTag("lock_pin_digit_$digit")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = digit,
                                    fontSize = if (compact) 20.sp else 24.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .size(btnSize)
                        .clip(CircleShape)
                        .clickable { onClear() }
                        .testTag("lock_pin_clear")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Limpiar PIN",
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .size(btnSize)
                        .clip(CircleShape)
                        .clickable { onDigit("0") }
                        .testTag("lock_pin_digit_0")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "0",
                            fontSize = if (compact) 20.sp else 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .size(btnSize)
                        .clip(CircleShape)
                        .clickable { onBackspace() }
                        .testTag("lock_pin_backspace")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Borrar dígito",
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Transparent,
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onCancel() }
                    .testTag("lock_pin_cancel")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "Volver",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag)
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.36f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.82f)
        )
    }
}

fun launchLockScreenDestination(
    context: Context,
    destination: LockQuickDestination,
    onNavigate: (AppScreen) -> Unit,
    onToast: (String) -> Unit
) {
    when (destination) {
        LockQuickDestination.CAMERA -> {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
                .onFailure { onToast("No se encontró una app de cámara disponible en este dispositivo.") }
        }
        LockQuickDestination.STORE -> onNavigate(AppScreen.NEXUS_STORE)
        LockQuickDestination.AI -> onNavigate(AppScreen.AI_ASSISTANT)
        LockQuickDestination.SETTINGS -> onNavigate(AppScreen.SETTINGS)
    }
}
