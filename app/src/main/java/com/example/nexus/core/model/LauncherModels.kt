package com.example.nexus.core.model

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable

enum class ThemeMode(val label: String) {
    DARK("Oscuro"),
    LIGHT("Claro"),
    SYSTEM("Sistema")
}

enum class AccentPreset(val label: String, val swatchHex: Long) {
    CYAN("Cian NEXUS", 0xFF38BDF8),
    EMERALD("Esmeralda", 0xFF34D399),
    INDIGO("Índigo", 0xFF818CF8),
    AMBER("Ámbar", 0xFFFBBF24),
    CORAL("Coral", 0xFFFB7185),
    VIOLET("Violeta", 0xFFA78BFA),
    ICE_MINT("Menta ártica", 0xFF2DD4BF),
    SLATE_BLUE("Azul acero", 0xFF60A5FA)
}

enum class IconPackStyle(val label: String) {
    SYSTEM("Sistema"),
    NEXUS_MONO("Monocromo NEXUS"),
    NEON_OUTLINE("Contorno neón"),
    DARK_GLASS("Cristal oscuro")
}

enum class AnimationSpeed(val label: String, val durationScale: Float) {
    FAST("Rápida", 0.6f),
    NORMAL("Normal", 1.0f),
    RELAXED("Suave", 1.4f),
    DISABLED("Desactivada", 0.0f)
}

enum class UpdateChannel(val label: String, val apiKey: String) {
    STABLE("Stable", "stable"),
    BETA("Beta", "beta"),
    DEVELOPMENT("Development", "development")
}

enum class IconShapePreset(val label: String) {
    SQUIRCLE("Squircle"),
    CIRCLE("Circular"),
    ROUNDED_SQUARE("Redondeado"),
    HEX_BADGE("Suave")
}

enum class DockStyle(val label: String) {
    FLOATING_GLASS("Cristal flotante"),
    PILL_SOLID("Cápsula sólida"),
    MINIMAL_CLEAR("Transparente")
}

enum class DockPosition(val label: String) {
    BOTTOM("Inferior"),
    CENTERED_WIDE("Centrado amplio")
}

enum class LayoutProfile(val label: String) {
    AUTO("Automático"),
    PHONE("Teléfono"),
    TABLET("Tablet")
}

enum class DrawerSortOrder(val label: String) {
    ALPHABETICAL("Alfabético"),
    RECENT_INSTALL("Instalación reciente"),
    MOST_USED("Más usadas")
}

enum class GestureAction(val label: String) {
    OPEN_DRAWER("Abrir cajón de apps"),
    OPEN_SEARCH("Buscar aplicaciones"),
    OPEN_SETTINGS("Abrir NEXUS Settings"),
    OPEN_APPS("Abrir NEXUS Apps"),
    OPEN_WALLPAPERS("Cambiar wallpaper"),
    OPEN_WIDGETS("Gestionar widgets"),
    EXPAND_NOTIFICATIONS("Panel de notificaciones"),
    DESKTOP_MENU("Menú del escritorio"),
    LOCK_SCREEN("Bloquear (NEXUS Lock)"),
    NONE("Ninguna")
}

enum class AppCategory(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritas"),
    COMMUNICATION("Comunicación"),
    PRODUCTIVITY("Productividad"),
    MEDIA("Multimedia"),
    TOOLS("Herramientas"),
    SYSTEM("Sistema"),
    OTHER("Otras")
}

enum class WallpaperSourceType {
    PRESET,
    CUSTOM_IMAGE,
    SYSTEM_DEFAULT
}

enum class ClockStyle(val label: String) {
    NEXUS_DISPLAY("Minimal NEXUS"),
    COMPACT_ROW("Compacto"),
    HIDDEN("Oculto")
}

enum class LockScreenClockStyle(val label: String) {
    GLASS_DISPLAY("NEXUS Glass"),
    STACKED_VERTICAL("Vertical"),
    CYBER_MONO("Retro Mono")
}

@Immutable
data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val installTime: Long,
    val updateTime: Long,
    val isSystemApp: Boolean,
    val category: AppCategory,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val launchCount: Int = 0,
    val iconBitmap: Bitmap? = null
) {
    val componentKey: String get() = "$packageName/$activityName"
}

enum class DesktopItemType {
    APP,
    FOLDER,
    SHORTCUT_SETTINGS,
    SHORTCUT_APPS,
    SHORTCUT_WALLPAPERS,
    SHORTCUT_UPDATER,
    SHORTCUT_DESKTOP_MODE,
    SHORTCUT_ECOSYSTEM,
    SHORTCUT_NEXUS_STORE,
    SHORTCUT_AI,
    SHORTCUT_LOCK_SCREEN
}

@Immutable
data class DesktopItem(
    val id: Long = 0,
    val page: Int = 0,
    val position: Int = 0,
    val type: DesktopItemType = DesktopItemType.APP,
    val packageName: String? = null,
    val activityName: String? = null,
    val folderId: Long? = null,
    val label: String = "",
    val isInDock: Boolean = false
)

@Immutable
data class AppFolder(
    val id: Long = 0,
    val name: String,
    val page: Int = 0,
    val position: Int = 0,
    val packages: List<String> = emptyList()
)

enum class NexusBuiltInWidgetType(val label: String, val subtitle: String) {
    CLOCK_WEATHER_STATUS("Reloj NEXUS", "Hora, fecha y estado rápido"),
    DEVICE_PULSE("Pulso del dispositivo", "Memoria RAM, batería y almacenamiento"),
    QUICK_HUB("Centro rápido", "Acceso directo a Store, Apps, Ajustes, Fondos y Actualizador")
}

@Immutable
data class PlacedWidget(
    val id: Long = 0,
    val page: Int = 0,
    val sortOrder: Int = 0,
    val appWidgetId: Int = -1,
    val providerPackage: String = "",
    val providerClass: String = "",
    val label: String = "",
    val spanColumns: Int = 4,
    val heightDp: Int = 140,
    val isBuiltIn: Boolean = false,
    val builtInType: NexusBuiltInWidgetType? = null
)

@Immutable
data class WallpaperPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val drawableRes: Int,
    val recommendedDark: Boolean = true
)

@Immutable
data class LauncherSettings(
    // Personalización
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.CYAN,
    val dynamicColor: Boolean = false,
    val iconShape: IconShapePreset = IconShapePreset.SQUIRCLE,
    val surfaceTransparency: Float = 0.72f,
    val smoothAnimations: Boolean = true,
    val clockStyle: ClockStyle = ClockStyle.NEXUS_DISPLAY,
    val showSearchBar: Boolean = true,
    val showAppLabels: Boolean = true,
    val showDate: Boolean = true,
    val use24HourClock: Boolean = true,

    // Pantalla
    val phoneColumns: Int = 4,
    val phoneRows: Int = 5,
    val tabletColumns: Int = 6,
    val tabletRows: Int = 5,
    val iconSizeDp: Int = 54,
    val labelSizeSp: Int = 12,
    val gridSpacingDp: Int = 12,
    val layoutProfile: LayoutProfile = LayoutProfile.AUTO,

    // Dock
    val showDock: Boolean = true,
    val dockMaxApps: Int = 5,
    val dockStyle: DockStyle = DockStyle.FLOATING_GLASS,
    val dockOpacity: Float = 0.78f,
    val dockIconSizeDp: Int = 50,
    val dockPosition: DockPosition = DockPosition.BOTTOM,

    // Aplicaciones
    val drawerSortOrder: DrawerSortOrder = DrawerSortOrder.ALPHABETICAL,
    val showDrawerCategories: Boolean = true,
    val showFavoritesStrip: Boolean = true,
    val showHiddenInVault: Boolean = false,

    // Gestos
    val swipeUpAction: GestureAction = GestureAction.OPEN_DRAWER,
    val swipeDownAction: GestureAction = GestureAction.OPEN_SEARCH,
    val doubleTapAction: GestureAction = GestureAction.OPEN_SETTINGS,
    val longPressAction: GestureAction = GestureAction.DESKTOP_MENU,

    // Rendimiento
    val reducedAnimations: Boolean = false,
    val lightweightMode: Boolean = false,
    val lowMemoryIcons: Boolean = false,

    // Wallpaper
    val wallpaperSource: WallpaperSourceType = WallpaperSourceType.PRESET,
    val selectedPresetId: String = "nexus_aurora",
    val customWallpaperPath: String = "",
    val wallpaperZoom: Float = 1.0f,
    val wallpaperOffsetX: Float = 0.0f,
    val wallpaperOffsetY: Float = 0.0f,

    // Sistema / Actualizador
    val postponedUpdateVersion: String = "",
    val lastUpdateCheckEpochMs: Long = 0L,
    val autoCheckUpdates: Boolean = true,
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val desktopPageCount: Int = 2,
    val initialSeedDone: Boolean = false,
    val builtInShortcutsSyncedV2: Boolean = false,

    // Iconos y animaciones avanzadas
    val iconPackStyle: IconPackStyle = IconPackStyle.SYSTEM,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,

    // Ecosistema, Navegador, Privacidad y Seguridad
    val nexusSearchBaseUrl: String = "http://127.0.0.1:8787",
    val nexusAiBaseUrl: String = "http://127.0.0.1:8790",
    val aiSaveHistory: Boolean = true,
    val heyNexusEnabled: Boolean = false,
    val aiVoiceRepliesEnabled: Boolean = true,
    val aiVoiceRate: Float = 1.05f,
    val aiContinuousMode: Boolean = true,
    val nexusDesktopHost: String = "",
    val browserHomeUrl: String = "https://www.android-x86.org/",
    val browserHttpsOnly: Boolean = true,
    val privacySaveSearchHistory: Boolean = true,
    val securityBlockHttpLinks: Boolean = true,
    val autoBackupReminder: Boolean = false,

    // Pantalla de bloqueo personalizada NEXUS
    val lockScreenEnabled: Boolean = true,
    val lockScreenOnWake: Boolean = false,
    val lockScreenClockStyle: LockScreenClockStyle = LockScreenClockStyle.GLASS_DISPLAY,
    val lockScreenOwnerText: String = "NEXUS OS · Powered by Android",
    val lockScreenShowDevicePulse: Boolean = true,
    val lockScreenShowQuickActions: Boolean = true,
    val lockScreenPinHash: String = "",
    val lockScreenPinSalt: String = "",
    val lockScreenShortcutSyncedV1: Boolean = false
)

enum class AppScreen {
    HOME,
    SETTINGS,
    APPS_MANAGER,
    WALLPAPER_MANAGER,
    UPDATE_CENTER,
    DESKTOP_MODE_INFO,
    ECOSYSTEM,
    AI_ASSISTANT,
    NEXUS_STORE
}

@Immutable
data class UpdateReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val publishedAt: String,
    val changelog: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val htmlUrl: String
)

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data class UpToDate(val currentVersion: String, val checkedAtMs: Long) : UpdateCheckState()
    data class UpdateAvailable(val release: UpdateReleaseInfo, val isPostponed: Boolean = false) : UpdateCheckState()
    data class Downloading(val release: UpdateReleaseInfo, val progressPercent: Int, val bytesDownloaded: Long) : UpdateCheckState()
    data class ReadyToInstall(
        val release: UpdateReleaseInfo,
        val apkPath: String,
        val sha256: String,
        val hashVerified: Boolean,
        val verifiedPackageName: String,
        val verifiedVersionName: String
    ) : UpdateCheckState()
    data class Error(val message: String) : UpdateCheckState()
}

@Immutable
data class LocalApkInspection(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val packageName: String,
    val appLabel: String,
    val versionName: String,
    val versionCode: Long,
    val isValid: Boolean,
    val errorMessage: String? = null
)

@Immutable
data class StoreProviderInfo(
    val id: String,
    val name: String,
    val description: String,
    val packageName: String?,
    val isInstalled: Boolean,
    val isAvailableNow: Boolean,
    val fallbackUrl: String?
)
