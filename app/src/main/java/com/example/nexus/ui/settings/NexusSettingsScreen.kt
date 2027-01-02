package com.example.nexus.ui.settings

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.nexus.core.model.AccentPreset
import com.example.nexus.core.model.AnimationSpeed
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.ClockStyle
import com.example.nexus.core.model.DockPosition
import com.example.nexus.core.model.DockStyle
import com.example.nexus.core.model.DrawerSortOrder
import com.example.nexus.core.model.GestureAction
import com.example.nexus.core.model.IconPackStyle
import com.example.nexus.core.model.IconShapePreset
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.LayoutProfile
import com.example.nexus.core.model.ThemeMode
import com.example.nexus.core.model.UpdateChannel
import com.example.nexus.lockscreen.LockScreenSettingsSection
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusSettingsScreen(
    settings: LauncherSettings,
    isDefaultLauncher: Boolean,
    installedAppsCount: Int,
    onBack: () -> Unit,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onRequestDefaultLauncher: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onExportSettingsJson: () -> String = { "{}" },
    onImportSettingsJson: (String) -> Unit = {},
    onSetLockPin: (String) -> Unit = {},
    onClearLockPin: () -> Unit = {},
    onTestLockScreen: () -> Unit = {},
    onResetAll: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showResetConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onExportSettingsJson().toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!raw.isNullOrBlank()) {
                onImportSettingsJson(raw)
            }
        }
    }

    val storageSummary = remember {
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        if (stat != null) {
            val total = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
            val free = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            "${String.format(Locale.US, "%.1f", free)} GB libres de ${String.format(Locale.US, "%.1f", total)} GB"
        } else "No disponible"
    }

    val ramSummary = remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        if (info.totalMem > 0L) {
            val freeMb = info.availMem / (1024L * 1024L)
            val totalMb = info.totalMem / (1024L * 1024L)
            "$freeMb MB libres / $totalMb MB totales"
        } else "No disponible"
    }

    val batterySummary = remember {
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val tempC = (b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        if (pct >= 0) "$pct% · ${String.format(Locale.US, "%.1f", tempC)} °C" else "No disponible"
    }

    val networkSummary = remember {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        when {
            caps == null -> "Sin conexión"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi activo"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Datos móviles activos"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet activo"
            else -> "Conectado"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NEXUS Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(16.dp)
            ) {
                // Default launcher banner
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (isDefaultLauncher) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(
                        1.dp,
                        if (isDefaultLauncher) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isDefaultLauncher) Icons.Rounded.CheckCircle else Icons.Rounded.Home,
                                contentDescription = null,
                                tint = if (isDefaultLauncher) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isDefaultLauncher) "NEXUS es tu launcher predeterminado"
                                else "Configurar como inicio predeterminado",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        if (!isDefaultLauncher) {
                            Button(
                                onClick = onRequestDefaultLauncher,
                                modifier = Modifier.testTag("set_default_launcher_button")
                            ) {
                                Text("Establecer como launcher predeterminado")
                            }
                        }
                    }
                }

                // 1. Personalización
                SettingsSection("Personalización", Icons.Rounded.Palette) {
                    LinkRow(Icons.Rounded.Wallpaper, "Wallpaper Manager", "Elegir fondo, ajustar encuadre y aplicar al sistema") {
                        onNavigate(AppScreen.WALLPAPER_MANAGER)
                    }
                    Text("Tema", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(ThemeMode.entries, settings.themeMode, { it.label }) { mode ->
                        onUpdateSettings { it.copy(themeMode = mode) }
                    }
                    Text("Color de acento", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(AccentPreset.entries) { preset ->
                            val active = settings.accentPreset == preset
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onUpdateSettings { it.copy(accentPreset = preset) } }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (active) 36.dp else 28.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.swatchHex))
                                )
                                if (active) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = preset.label,
                                        tint = Color.Black.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        ToggleRow("Colores dinámicos (Material You)", settings.dynamicColor) { v ->
                            onUpdateSettings { it.copy(dynamicColor = v) }
                        }
                    }
                    Text("Forma de iconos", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(IconShapePreset.entries, settings.iconShape, { it.label }) { shape ->
                        onUpdateSettings { it.copy(iconShape = shape) }
                    }
                    Text("Pack de iconos", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(IconPackStyle.entries, settings.iconPackStyle, { it.label }) { pack ->
                        onUpdateSettings { it.copy(iconPackStyle = pack) }
                    }
                    Text("Estilo de reloj", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(ClockStyle.entries, settings.clockStyle, { it.label }) { style ->
                        onUpdateSettings { it.copy(clockStyle = style) }
                    }
                    ToggleRow("Reloj de 24 horas", settings.use24HourClock) { v ->
                        onUpdateSettings { it.copy(use24HourClock = v) }
                    }
                    ToggleRow("Mostrar fecha", settings.showDate) { v ->
                        onUpdateSettings { it.copy(showDate = v) }
                    }
                    ToggleRow("Mostrar barra de búsqueda", settings.showSearchBar) { v ->
                        onUpdateSettings { it.copy(showSearchBar = v) }
                    }
                    ToggleRow("Mostrar nombres de apps", settings.showAppLabels) { v ->
                        onUpdateSettings { it.copy(showAppLabels = v) }
                    }
                    SliderRow("Transparencia de paneles", settings.surfaceTransparency, 0.45f..0.95f, "${(settings.surfaceTransparency * 100).toInt()}%") { v ->
                        onUpdateSettings { it.copy(surfaceTransparency = v) }
                    }
                }

                // 1b. Pantalla de bloqueo NEXUS
                LockScreenSettingsSection(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onSetPin = onSetLockPin,
                    onClearPin = onClearLockPin,
                    onTestLockScreen = onTestLockScreen
                )

                // 2. Pantalla
                SettingsSection("Pantalla", Icons.Rounded.DisplaySettings) {
                    Text("Perfil de diseño", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(LayoutProfile.entries, settings.layoutProfile, { it.label }) { profile ->
                        onUpdateSettings { it.copy(layoutProfile = profile) }
                    }
                    SliderRow("Columnas en teléfono", settings.phoneColumns.toFloat(), 3f..6f, "${settings.phoneColumns}") { v ->
                        onUpdateSettings { it.copy(phoneColumns = v.toInt()) }
                    }
                    SliderRow("Columnas en tablet", settings.tabletColumns.toFloat(), 4f..8f, "${settings.tabletColumns}") { v ->
                        onUpdateSettings { it.copy(tabletColumns = v.toInt()) }
                    }
                    SliderRow("Páginas del escritorio", settings.desktopPageCount.toFloat(), 1f..5f, "${settings.desktopPageCount}") { v ->
                        onUpdateSettings { it.copy(desktopPageCount = v.toInt()) }
                    }
                    SliderRow("Tamaño de iconos", settings.iconSizeDp.toFloat(), 42f..68f, "${settings.iconSizeDp} dp") { v ->
                        onUpdateSettings { it.copy(iconSizeDp = v.toInt()) }
                    }
                    SliderRow("Tamaño de etiquetas", settings.labelSizeSp.toFloat(), 10f..16f, "${settings.labelSizeSp} sp") { v ->
                        onUpdateSettings { it.copy(labelSizeSp = v.toInt()) }
                    }
                    SliderRow("Espaciado de cuadrícula", settings.gridSpacingDp.toFloat(), 4f..24f, "${settings.gridSpacingDp} dp") { v ->
                        onUpdateSettings { it.copy(gridSpacingDp = v.toInt()) }
                    }
                }

                // 3. Dock
                SettingsSection("Dock", Icons.Rounded.Dock) {
                    ToggleRow("Mostrar dock inferior", settings.showDock) { v ->
                        onUpdateSettings { it.copy(showDock = v) }
                    }
                    SliderRow("Cantidad de apps en dock", settings.dockMaxApps.toFloat(), 3f..6f, "${settings.dockMaxApps}") { v ->
                        onUpdateSettings { it.copy(dockMaxApps = v.toInt()) }
                    }
                    SliderRow("Tamaño de iconos del dock", settings.dockIconSizeDp.toFloat(), 40f..62f, "${settings.dockIconSizeDp} dp") { v ->
                        onUpdateSettings { it.copy(dockIconSizeDp = v.toInt()) }
                    }
                    SliderRow("Opacidad del dock", settings.dockOpacity, 0.35f..1.0f, "${(settings.dockOpacity * 100).toInt()}%") { v ->
                        onUpdateSettings { it.copy(dockOpacity = v) }
                    }
                    Text("Estilo del dock", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(DockStyle.entries, settings.dockStyle, { it.label }) { st ->
                        onUpdateSettings { it.copy(dockStyle = st) }
                    }
                    Text("Posición en tablet", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(DockPosition.entries, settings.dockPosition, { it.label }) { pos ->
                        onUpdateSettings { it.copy(dockPosition = pos) }
                    }
                }

                // 4. Aplicaciones
                SettingsSection("Aplicaciones", Icons.Rounded.Apps) {
                    LinkRow(Icons.Rounded.Apps, "Abrir NEXUS Apps", "$installedAppsCount aplicaciones detectadas, tiendas y APK") {
                        onNavigate(AppScreen.APPS_MANAGER)
                    }
                    Text("Orden del cajón", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(DrawerSortOrder.entries, settings.drawerSortOrder, { it.label }) { ord ->
                        onUpdateSettings { it.copy(drawerSortOrder = ord) }
                    }
                    ToggleRow("Mostrar categorías en el cajón", settings.showDrawerCategories) { v ->
                        onUpdateSettings { it.copy(showDrawerCategories = v) }
                    }
                    ToggleRow("Mostrar fila de favoritas", settings.showFavoritesStrip) { v ->
                        onUpdateSettings { it.copy(showFavoritesStrip = v) }
                    }
                }

                // 5. Gestos
                SettingsSection("Gestos", Icons.Rounded.Gesture) {
                    GestureSelector("Deslizar hacia arriba", settings.swipeUpAction) { act ->
                        onUpdateSettings { it.copy(swipeUpAction = act) }
                    }
                    GestureSelector("Deslizar hacia abajo", settings.swipeDownAction) { act ->
                        onUpdateSettings { it.copy(swipeDownAction = act) }
                    }
                    GestureSelector("Doble toque en escritorio", settings.doubleTapAction) { act ->
                        onUpdateSettings { it.copy(doubleTapAction = act) }
                    }
                    GestureSelector("Pulsación larga en escritorio", settings.longPressAction) { act ->
                        onUpdateSettings { it.copy(longPressAction = act) }
                    }
                }

                // 6. Rendimiento
                SettingsSection("Rendimiento", Icons.Rounded.Speed) {
                    Text("Velocidad de animaciones", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(AnimationSpeed.entries, settings.animationSpeed, { it.label }) { spd ->
                        onUpdateSettings { it.copy(animationSpeed = spd, reducedAnimations = spd == AnimationSpeed.DISABLED) }
                    }
                    ToggleRow("Animaciones reducidas", settings.reducedAnimations) { v ->
                        onUpdateSettings { it.copy(reducedAnimations = v) }
                    }
                    ToggleRow("Modo ligero (menos sombras/transparencias)", settings.lightweightMode) { v ->
                        onUpdateSettings { it.copy(lightweightMode = v) }
                    }
                    ToggleRow("Iconos de baja memoria (RAM reducida)", settings.lowMemoryIcons) { v ->
                        onUpdateSettings { it.copy(lowMemoryIcons = v) }
                    }
                }

                // 7. Almacenamiento
                SettingsSection("Almacenamiento", Icons.Rounded.Storage) {
                    Text("Espacio del dispositivo: $storageSummary", style = MaterialTheme.typography.bodyMedium)
                    Text("Memoria RAM: $ramSummary", style = MaterialTheme.typography.bodyMedium)
                    Text("Batería actual: $batterySummary", style = MaterialTheme.typography.bodyMedium)
                }

                // 8. Red
                SettingsSection("Red", Icons.Rounded.Wifi) {
                    Text("Estado de red: $networkSummary", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = settings.nexusSearchBaseUrl,
                        onValueChange = { url -> onUpdateSettings { it.copy(nexusSearchBaseUrl = url) } },
                        label = { Text("Endpoint NEXUS Search Backend") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settings.nexusDesktopHost,
                        onValueChange = { host -> onUpdateSettings { it.copy(nexusDesktopHost = host) } },
                        label = { Text("Host NEXUS Desktop (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 9. Privacidad
                SettingsSection("Privacidad", Icons.Rounded.Lock) {
                    ToggleRow("Guardar historial local en NEXUS Search", settings.privacySaveSearchHistory) { v ->
                        onUpdateSettings { it.copy(privacySaveSearchHistory = v) }
                    }
                    ToggleRow("Solo HTTPS en NEXUS Browser", settings.browserHttpsOnly) { v ->
                        onUpdateSettings { it.copy(browserHttpsOnly = v) }
                    }
                }

                // 10. Seguridad
                SettingsSection("Seguridad", Icons.Rounded.Security) {
                    ToggleRow("Bloquear enlaces HTTP externos inseguros", settings.securityBlockHttpLinks) { v ->
                        onUpdateSettings { it.copy(securityBlockHttpLinks = v) }
                    }
                    Text(
                        text = "NEXUS verifica la integridad de APKs mediante SHA-256 cuando está publicado y nunca ejecuta instalaciones silenciosas.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 11. Actualizaciones e Integraciones
                SettingsSection("Actualizaciones", Icons.Rounded.SystemUpdate) {
                    Text("Canal de lanzamiento", style = MaterialTheme.typography.labelLarge)
                    EnumChipRow(UpdateChannel.entries, settings.updateChannel, { it.label }) { ch ->
                        onUpdateSettings { it.copy(updateChannel = ch) }
                    }
                    ToggleRow("Comprobar actualizaciones automáticamente", settings.autoCheckUpdates) { v ->
                        onUpdateSettings { it.copy(autoCheckUpdates = v) }
                    }
                    LinkRow(Icons.Rounded.SystemUpdate, "NEXUS Update Center", "Versión v${BuildConfig.VERSION_NAME} · ${settings.updateChannel.label}") {
                        onNavigate(AppScreen.UPDATE_CENTER)
                    }
                }

                SettingsSection("Integraciones", Icons.Rounded.Hub) {
                    LinkRow(Icons.Rounded.AutoAwesome, "NEXUS.AI Live (Gemini Real)", "Voz bidireccional, \"Hey Nexus\", cámara y pantalla compartida") {
                        onNavigate(AppScreen.AI_ASSISTANT)
                    }
                    OutlinedTextField(
                        value = settings.nexusAiBaseUrl,
                        onValueChange = { url -> onUpdateSettings { it.copy(nexusAiBaseUrl = url) } },
                        label = { Text("URL servidor NEXUS AI Core") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LinkRow(Icons.Rounded.Hub, "NEXUS Ecosystem", "Desktop, Android virtual, NEXUS Search y Browser") {
                        onNavigate(AppScreen.ECOSYSTEM)
                    }
                    LinkRow(Icons.Rounded.DesktopWindows, "NEXUS Desktop Mode (Diagnóstico)", "Capacidades de ventanas libres y hoja de ruta NEXUS OS") {
                        onNavigate(AppScreen.DESKTOP_MODE_INFO)
                    }
                }

                // 12. Información del dispositivo y Opciones avanzadas
                SettingsSection("Información del dispositivo", Icons.Rounded.Info) {
                    Text(
                        text = "Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Paquete: ${BuildConfig.APPLICATION_ID} · v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SettingsSection("Opciones avanzadas", Icons.Rounded.Tune) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("nexus-launcher-backup.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Exportar JSON")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Importar JSON")
                        }
                    }
                    ToggleRow("Recordatorio de copia de seguridad", settings.autoBackupReminder) { v ->
                        onUpdateSettings { it.copy(autoBackupReminder = v) }
                    }
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Restaurar ajustes y escritorio")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("¿Restaurar NEXUS Launcher?") },
            text = { Text("Se restablecerán los ajustes visuales, carpetas iniciales y accesos del escritorio. No se desinstalará ninguna aplicación.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetAll()
                }) { Text("Restaurar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun <T> EnumChipRow(
    values: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(values) { item ->
            FilterChip(
                selected = item == selected,
                onClick = { onSelect(item) },
                label = { Text(labelOf(item)) }
            )
        }
    }
}

@Composable
private fun GestureSelector(
    title: String,
    selected: GestureAction,
    onSelect: (GestureAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        EnumChipRow(GestureAction.entries, selected, { it.label }, onSelect)
    }
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
