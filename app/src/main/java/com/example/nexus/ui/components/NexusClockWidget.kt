package com.example.nexus.ui.components

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.nexus.core.model.ClockStyle
import com.example.nexus.core.model.NexusBuiltInWidgetType
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NexusClockHeader(
    style: ClockStyle,
    use24Hour: Boolean,
    showDate: Boolean,
    onClockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (style == ClockStyle.HIDDEN) return

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            val delayMs = 60_000L - (nowMs % 60_000L) + 150L
            delay(delayMs.coerceAtLeast(1_000L))
        }
    }

    val timePattern = if (use24Hour) "HH:mm" else "hh:mm"
    val timeText = remember(nowMs / 60_000L, use24Hour) {
        SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(nowMs))
    }
    val dateText = remember(nowMs / 3_600_000L) {
        SimpleDateFormat("EEE, d 'de' MMMM", Locale.forLanguageTag("es-ES"))
            .format(Date(nowMs))
            .replaceFirstChar { it.uppercase() }
    }

    when (style) {
        ClockStyle.NEXUS_DISPLAY -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onClockClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 54.sp,
                        letterSpacing = (-2).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White
                )
                if (showDate) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
        ClockStyle.COMPACT_ROW -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClockClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                if (showDate) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
        ClockStyle.HIDDEN -> Unit
    }
}

private data class DeviceTelemetry(
    val ramUsedPercent: Float,
    val ramLabel: String,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkLabel: String,
    val storageUsedPercent: Float,
    val storageLabel: String
)

private fun readDeviceTelemetry(context: Context): DeviceTelemetry {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
    val usedRamMb = ((memInfo.totalMem - memInfo.availMem) / (1024L * 1024L)).coerceAtLeast(0L)
    val ramPct = (usedRamMb.toFloat() / totalRamMb.toFloat()).coerceIn(0f, 1f)

    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 100

    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
    val networkLabel = when {
        caps == null -> "Sin red"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Móvil"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Conectado"
    }

    val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
    val totalStorageGb = if (stat != null) stat.totalBytes / (1024.0 * 1024.0 * 1024.0) else 64.0
    val availStorageGb = if (stat != null) stat.availableBytes / (1024.0 * 1024.0 * 1024.0) else 32.0
    val usedStorageGb = (totalStorageGb - availStorageGb).coerceAtLeast(0.0)
    val storagePct = (usedStorageGb / totalStorageGb.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

    return DeviceTelemetry(
        ramUsedPercent = ramPct,
        ramLabel = "${String.format(Locale.US, "%.1f", usedRamMb / 1024.0)}/${String.format(Locale.US, "%.1f", totalRamMb / 1024.0)} GB",
        batteryPercent = batteryPct,
        isCharging = isCharging,
        networkLabel = networkLabel,
        storageUsedPercent = storagePct,
        storageLabel = "${usedStorageGb.toInt()}/${totalStorageGb.toInt()} GB"
    )
}

@Composable
fun NexusBuiltInWidgetCard(
    type: NexusBuiltInWidgetType,
    surfaceAlpha: Float,
    use24Hour: Boolean = true,
    showDate: Boolean = true,
    lightweightMode: Boolean = false,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWallpapers: () -> Unit,
    onOpenUpdater: () -> Unit,
    onOpenStore: () -> Unit = onOpenApps,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = surfaceAlpha.coerceIn(0.45f, 0.94f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier.fillMaxWidth()
    ) {
        when (type) {
            NexusBuiltInWidgetType.DEVICE_PULSE -> {
                var telemetry by remember { mutableStateOf(readDeviceTelemetry(context)) }
                LaunchedEffect(lightweightMode) {
                    val intervalMs = if (lightweightMode) 60_000L else 20_000L
                    while (true) {
                        delay(intervalMs)
                        telemetry = readDeviceTelemetry(context)
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "PULSO DEL SISTEMA",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryChargingFull,
                                contentDescription = "Batería",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${telemetry.batteryPercent}%" + (if (telemetry.isCharging) " ⚡" else "") + " · ${telemetry.networkLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MetricBar(
                            icon = Icons.Rounded.Memory,
                            title = "RAM",
                            value = telemetry.ramLabel,
                            progress = telemetry.ramUsedPercent,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBar(
                            icon = Icons.Rounded.Storage,
                            title = "Almac.",
                            value = telemetry.storageLabel,
                            progress = telemetry.storageUsedPercent,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            NexusBuiltInWidgetType.CLOCK_WEATHER_STATUS -> {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    NexusClockHeader(
                        style = ClockStyle.COMPACT_ROW,
                        use24Hour = use24Hour,
                        showDate = showDate,
                        onClockClick = onOpenSettings
                    )
                }
            }
            NexusBuiltInWidgetType.QUICK_HUB -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        text = "CENTRO RÁPIDO NEXUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        QuickHubButton("Store", Icons.Rounded.Storefront, onOpenStore, Modifier.weight(1f))
                        QuickHubButton("Apps", Icons.Rounded.Apps, onOpenApps, Modifier.weight(1f))
                        QuickHubButton("Ajustes", Icons.Rounded.Settings, onOpenSettings, Modifier.weight(1f))
                        QuickHubButton("Fondos", Icons.Rounded.Wallpaper, onOpenWallpapers, Modifier.weight(1f))
                        QuickHubButton("Updates", Icons.Rounded.SystemUpdate, onOpenUpdater, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBar(
    icon: ImageVector,
    title: String,
    value: String,
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = color.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun QuickHubButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
