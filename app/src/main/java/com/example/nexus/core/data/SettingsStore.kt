package com.example.nexus.core.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.nexus.core.model.AccentPreset
import com.example.nexus.core.model.AnimationSpeed
import com.example.nexus.core.model.ClockStyle
import com.example.nexus.core.model.DockPosition
import com.example.nexus.core.model.DockStyle
import com.example.nexus.core.model.DrawerSortOrder
import com.example.nexus.core.model.GestureAction
import com.example.nexus.core.model.IconPackStyle
import com.example.nexus.core.model.IconShapePreset
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.LayoutProfile
import com.example.nexus.core.model.LockScreenClockStyle
import com.example.nexus.core.model.ThemeMode
import com.example.nexus.core.model.UpdateChannel
import com.example.nexus.core.model.WallpaperSourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.nexusSettingsDataStore by preferencesDataStore(name = "nexus_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ICON_SHAPE = stringPreferencesKey("icon_shape")
        val SURFACE_TRANSPARENCY = floatPreferencesKey("surface_transparency")
        val SMOOTH_ANIMATIONS = booleanPreferencesKey("smooth_animations")
        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val SHOW_SEARCH_BAR = booleanPreferencesKey("show_search_bar")
        val SHOW_APP_LABELS = booleanPreferencesKey("show_app_labels")
        val SHOW_DATE = booleanPreferencesKey("show_date")
        val USE_24H_CLOCK = booleanPreferencesKey("use_24h_clock")

        val PHONE_COLUMNS = intPreferencesKey("phone_columns")
        val PHONE_ROWS = intPreferencesKey("phone_rows")
        val TABLET_COLUMNS = intPreferencesKey("tablet_columns")
        val TABLET_ROWS = intPreferencesKey("tablet_rows")
        val ICON_SIZE_DP = intPreferencesKey("icon_size_dp")
        val LABEL_SIZE_SP = intPreferencesKey("label_size_sp")
        val GRID_SPACING_DP = intPreferencesKey("grid_spacing_dp")
        val LAYOUT_PROFILE = stringPreferencesKey("layout_profile")

        val SHOW_DOCK = booleanPreferencesKey("show_dock")
        val DOCK_MAX_APPS = intPreferencesKey("dock_max_apps")
        val DOCK_STYLE = stringPreferencesKey("dock_style")
        val DOCK_OPACITY = floatPreferencesKey("dock_opacity")
        val DOCK_ICON_SIZE_DP = intPreferencesKey("dock_icon_size_dp")
        val DOCK_POSITION = stringPreferencesKey("dock_position")

        val DRAWER_SORT_ORDER = stringPreferencesKey("drawer_sort_order")
        val SHOW_DRAWER_CATEGORIES = booleanPreferencesKey("show_drawer_categories")
        val SHOW_FAVORITES_STRIP = booleanPreferencesKey("show_favorites_strip")
        val SHOW_HIDDEN_IN_VAULT = booleanPreferencesKey("show_hidden_in_vault")

        val SWIPE_UP_ACTION = stringPreferencesKey("swipe_up_action")
        val SWIPE_DOWN_ACTION = stringPreferencesKey("swipe_down_action")
        val DOUBLE_TAP_ACTION = stringPreferencesKey("double_tap_action")
        val LONG_PRESS_ACTION = stringPreferencesKey("long_press_action")

        val REDUCED_ANIMATIONS = booleanPreferencesKey("reduced_animations")
        val LIGHTWEIGHT_MODE = booleanPreferencesKey("lightweight_mode")
        val LOW_MEMORY_ICONS = booleanPreferencesKey("low_memory_icons")

        val WALLPAPER_SOURCE = stringPreferencesKey("wallpaper_source")
        val SELECTED_PRESET_ID = stringPreferencesKey("selected_preset_id")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val WALLPAPER_ZOOM = floatPreferencesKey("wallpaper_zoom")
        val WALLPAPER_OFFSET_X = floatPreferencesKey("wallpaper_offset_x")
        val WALLPAPER_OFFSET_Y = floatPreferencesKey("wallpaper_offset_y")

        val POSTPONED_UPDATE_VERSION = stringPreferencesKey("postponed_update_version")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val DESKTOP_PAGE_COUNT = intPreferencesKey("desktop_page_count")
        val INITIAL_SEED_DONE = booleanPreferencesKey("initial_seed_done")
        val BUILT_IN_SHORTCUTS_SYNCED_V2 = booleanPreferencesKey("built_in_shortcuts_synced_v2")
        val UPDATE_CHANNEL = stringPreferencesKey("update_channel")
        val ICON_PACK_STYLE = stringPreferencesKey("icon_pack_style")
        val ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        val NEXUS_SEARCH_URL = stringPreferencesKey("nexus_search_url")
        val NEXUS_AI_URL = stringPreferencesKey("nexus_ai_url")
        val AI_SAVE_HISTORY = booleanPreferencesKey("ai_save_history")
        val HEY_NEXUS_ENABLED = booleanPreferencesKey("hey_nexus_enabled")
        val AI_VOICE_REPLIES_ENABLED = booleanPreferencesKey("ai_voice_replies_enabled")
        val AI_VOICE_RATE = floatPreferencesKey("ai_voice_rate")
        val AI_CONTINUOUS_MODE = booleanPreferencesKey("ai_continuous_mode")
        val NEXUS_DESKTOP_HOST = stringPreferencesKey("nexus_desktop_host")
        val BROWSER_HOME_URL = stringPreferencesKey("browser_home_url")
        val BROWSER_HTTPS_ONLY = booleanPreferencesKey("browser_https_only")
        val PRIVACY_SAVE_SEARCH_HISTORY = booleanPreferencesKey("privacy_save_search_history")
        val SECURITY_BLOCK_HTTP = booleanPreferencesKey("security_block_http")
        val AUTO_BACKUP_REMINDER = booleanPreferencesKey("auto_backup_reminder")

        val LOCK_SCREEN_ENABLED = booleanPreferencesKey("lock_screen_enabled")
        val LOCK_SCREEN_ON_WAKE = booleanPreferencesKey("lock_screen_on_wake")
        val LOCK_SCREEN_CLOCK_STYLE = stringPreferencesKey("lock_screen_clock_style")
        val LOCK_SCREEN_OWNER_TEXT = stringPreferencesKey("lock_screen_owner_text")
        val LOCK_SCREEN_SHOW_PULSE = booleanPreferencesKey("lock_screen_show_pulse")
        val LOCK_SCREEN_SHOW_QUICK_ACTIONS = booleanPreferencesKey("lock_screen_show_quick_actions")
        val LOCK_SCREEN_PIN_HASH = stringPreferencesKey("lock_screen_pin_hash")
        val LOCK_SCREEN_PIN_SALT = stringPreferencesKey("lock_screen_pin_salt")
        val LOCK_SCREEN_SHORTCUT_SYNCED_V1 = booleanPreferencesKey("lock_screen_shortcut_synced_v1")
    }

    val settingsFlow: Flow<LauncherSettings> = context.nexusSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw exception
        }
        .map { prefs -> mapPrefsToSettings(prefs) }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        context.nexusSettingsDataStore.edit { prefs ->
            val updated = transform(mapPrefsToSettings(prefs))
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.ACCENT_PRESET] = updated.accentPreset.name
            prefs[Keys.DYNAMIC_COLOR] = updated.dynamicColor
            prefs[Keys.ICON_SHAPE] = updated.iconShape.name
            prefs[Keys.SURFACE_TRANSPARENCY] = updated.surfaceTransparency
            prefs[Keys.SMOOTH_ANIMATIONS] = updated.smoothAnimations
            prefs[Keys.CLOCK_STYLE] = updated.clockStyle.name
            prefs[Keys.SHOW_SEARCH_BAR] = updated.showSearchBar
            prefs[Keys.SHOW_APP_LABELS] = updated.showAppLabels
            prefs[Keys.SHOW_DATE] = updated.showDate
            prefs[Keys.USE_24H_CLOCK] = updated.use24HourClock

            prefs[Keys.PHONE_COLUMNS] = updated.phoneColumns
            prefs[Keys.PHONE_ROWS] = updated.phoneRows
            prefs[Keys.TABLET_COLUMNS] = updated.tabletColumns
            prefs[Keys.TABLET_ROWS] = updated.tabletRows
            prefs[Keys.ICON_SIZE_DP] = updated.iconSizeDp
            prefs[Keys.LABEL_SIZE_SP] = updated.labelSizeSp
            prefs[Keys.GRID_SPACING_DP] = updated.gridSpacingDp
            prefs[Keys.LAYOUT_PROFILE] = updated.layoutProfile.name

            prefs[Keys.SHOW_DOCK] = updated.showDock
            prefs[Keys.DOCK_MAX_APPS] = updated.dockMaxApps
            prefs[Keys.DOCK_STYLE] = updated.dockStyle.name
            prefs[Keys.DOCK_OPACITY] = updated.dockOpacity
            prefs[Keys.DOCK_ICON_SIZE_DP] = updated.dockIconSizeDp
            prefs[Keys.DOCK_POSITION] = updated.dockPosition.name

            prefs[Keys.DRAWER_SORT_ORDER] = updated.drawerSortOrder.name
            prefs[Keys.SHOW_DRAWER_CATEGORIES] = updated.showDrawerCategories
            prefs[Keys.SHOW_FAVORITES_STRIP] = updated.showFavoritesStrip
            prefs[Keys.SHOW_HIDDEN_IN_VAULT] = updated.showHiddenInVault

            prefs[Keys.SWIPE_UP_ACTION] = updated.swipeUpAction.name
            prefs[Keys.SWIPE_DOWN_ACTION] = updated.swipeDownAction.name
            prefs[Keys.DOUBLE_TAP_ACTION] = updated.doubleTapAction.name
            prefs[Keys.LONG_PRESS_ACTION] = updated.longPressAction.name

            prefs[Keys.REDUCED_ANIMATIONS] = updated.reducedAnimations
            prefs[Keys.LIGHTWEIGHT_MODE] = updated.lightweightMode
            prefs[Keys.LOW_MEMORY_ICONS] = updated.lowMemoryIcons

            prefs[Keys.WALLPAPER_SOURCE] = updated.wallpaperSource.name
            prefs[Keys.SELECTED_PRESET_ID] = updated.selectedPresetId
            prefs[Keys.CUSTOM_WALLPAPER_PATH] = updated.customWallpaperPath
            prefs[Keys.WALLPAPER_ZOOM] = updated.wallpaperZoom
            prefs[Keys.WALLPAPER_OFFSET_X] = updated.wallpaperOffsetX
            prefs[Keys.WALLPAPER_OFFSET_Y] = updated.wallpaperOffsetY

            prefs[Keys.POSTPONED_UPDATE_VERSION] = updated.postponedUpdateVersion
            prefs[Keys.LAST_UPDATE_CHECK_MS] = updated.lastUpdateCheckEpochMs
            prefs[Keys.AUTO_CHECK_UPDATES] = updated.autoCheckUpdates
            prefs[Keys.DESKTOP_PAGE_COUNT] = updated.desktopPageCount
            prefs[Keys.INITIAL_SEED_DONE] = updated.initialSeedDone
            prefs[Keys.BUILT_IN_SHORTCUTS_SYNCED_V2] = updated.builtInShortcutsSyncedV2
            prefs[Keys.UPDATE_CHANNEL] = updated.updateChannel.name
            prefs[Keys.ICON_PACK_STYLE] = updated.iconPackStyle.name
            prefs[Keys.ANIMATION_SPEED] = updated.animationSpeed.name
            prefs[Keys.NEXUS_SEARCH_URL] = updated.nexusSearchBaseUrl
            prefs[Keys.NEXUS_AI_URL] = updated.nexusAiBaseUrl
            prefs[Keys.AI_SAVE_HISTORY] = updated.aiSaveHistory
            prefs[Keys.HEY_NEXUS_ENABLED] = updated.heyNexusEnabled
            prefs[Keys.AI_VOICE_REPLIES_ENABLED] = updated.aiVoiceRepliesEnabled
            prefs[Keys.AI_VOICE_RATE] = updated.aiVoiceRate
            prefs[Keys.AI_CONTINUOUS_MODE] = updated.aiContinuousMode
            prefs[Keys.NEXUS_DESKTOP_HOST] = updated.nexusDesktopHost
            prefs[Keys.BROWSER_HOME_URL] = updated.browserHomeUrl
            prefs[Keys.BROWSER_HTTPS_ONLY] = updated.browserHttpsOnly
            prefs[Keys.PRIVACY_SAVE_SEARCH_HISTORY] = updated.privacySaveSearchHistory
            prefs[Keys.SECURITY_BLOCK_HTTP] = updated.securityBlockHttpLinks
            prefs[Keys.AUTO_BACKUP_REMINDER] = updated.autoBackupReminder

            prefs[Keys.LOCK_SCREEN_ENABLED] = updated.lockScreenEnabled
            prefs[Keys.LOCK_SCREEN_ON_WAKE] = updated.lockScreenOnWake
            prefs[Keys.LOCK_SCREEN_CLOCK_STYLE] = updated.lockScreenClockStyle.name
            prefs[Keys.LOCK_SCREEN_OWNER_TEXT] = updated.lockScreenOwnerText
            prefs[Keys.LOCK_SCREEN_SHOW_PULSE] = updated.lockScreenShowDevicePulse
            prefs[Keys.LOCK_SCREEN_SHOW_QUICK_ACTIONS] = updated.lockScreenShowQuickActions
            prefs[Keys.LOCK_SCREEN_PIN_HASH] = updated.lockScreenPinHash
            prefs[Keys.LOCK_SCREEN_PIN_SALT] = updated.lockScreenPinSalt
            prefs[Keys.LOCK_SCREEN_SHORTCUT_SYNCED_V1] = updated.lockScreenShortcutSyncedV1
        }
    }

    suspend fun resetToDefaults() {
        context.nexusSettingsDataStore.edit { prefs ->
            val seeded = prefs[Keys.INITIAL_SEED_DONE] ?: false
            prefs.clear()
            prefs[Keys.INITIAL_SEED_DONE] = seeded
        }
    }

    private fun mapPrefsToSettings(prefs: Preferences): LauncherSettings {
        return LauncherSettings(
            themeMode = safeEnum(prefs[Keys.THEME_MODE], ThemeMode.DARK),
            accentPreset = safeEnum(prefs[Keys.ACCENT_PRESET], AccentPreset.CYAN),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            iconShape = safeEnum(prefs[Keys.ICON_SHAPE], IconShapePreset.SQUIRCLE),
            surfaceTransparency = prefs[Keys.SURFACE_TRANSPARENCY] ?: 0.72f,
            smoothAnimations = prefs[Keys.SMOOTH_ANIMATIONS] ?: true,
            clockStyle = safeEnum(prefs[Keys.CLOCK_STYLE], ClockStyle.NEXUS_DISPLAY),
            showSearchBar = prefs[Keys.SHOW_SEARCH_BAR] ?: true,
            showAppLabels = prefs[Keys.SHOW_APP_LABELS] ?: true,
            showDate = prefs[Keys.SHOW_DATE] ?: true,
            use24HourClock = prefs[Keys.USE_24H_CLOCK] ?: true,
            phoneColumns = prefs[Keys.PHONE_COLUMNS] ?: 4,
            phoneRows = prefs[Keys.PHONE_ROWS] ?: 5,
            tabletColumns = prefs[Keys.TABLET_COLUMNS] ?: 6,
            tabletRows = prefs[Keys.TABLET_ROWS] ?: 5,
            iconSizeDp = prefs[Keys.ICON_SIZE_DP] ?: 54,
            labelSizeSp = prefs[Keys.LABEL_SIZE_SP] ?: 12,
            gridSpacingDp = prefs[Keys.GRID_SPACING_DP] ?: 12,
            layoutProfile = safeEnum(prefs[Keys.LAYOUT_PROFILE], LayoutProfile.AUTO),
            showDock = prefs[Keys.SHOW_DOCK] ?: true,
            dockMaxApps = prefs[Keys.DOCK_MAX_APPS] ?: 5,
            dockStyle = safeEnum(prefs[Keys.DOCK_STYLE], DockStyle.FLOATING_GLASS),
            dockOpacity = prefs[Keys.DOCK_OPACITY] ?: 0.78f,
            dockIconSizeDp = prefs[Keys.DOCK_ICON_SIZE_DP] ?: 50,
            dockPosition = safeEnum(prefs[Keys.DOCK_POSITION], DockPosition.BOTTOM),
            drawerSortOrder = safeEnum(prefs[Keys.DRAWER_SORT_ORDER], DrawerSortOrder.ALPHABETICAL),
            showDrawerCategories = prefs[Keys.SHOW_DRAWER_CATEGORIES] ?: true,
            showFavoritesStrip = prefs[Keys.SHOW_FAVORITES_STRIP] ?: true,
            showHiddenInVault = prefs[Keys.SHOW_HIDDEN_IN_VAULT] ?: false,
            swipeUpAction = safeEnum(prefs[Keys.SWIPE_UP_ACTION], GestureAction.OPEN_DRAWER),
            swipeDownAction = safeEnum(prefs[Keys.SWIPE_DOWN_ACTION], GestureAction.OPEN_SEARCH),
            doubleTapAction = safeEnum(prefs[Keys.DOUBLE_TAP_ACTION], GestureAction.OPEN_SETTINGS),
            longPressAction = safeEnum(prefs[Keys.LONG_PRESS_ACTION], GestureAction.DESKTOP_MENU),
            reducedAnimations = prefs[Keys.REDUCED_ANIMATIONS] ?: false,
            lightweightMode = prefs[Keys.LIGHTWEIGHT_MODE] ?: false,
            lowMemoryIcons = prefs[Keys.LOW_MEMORY_ICONS] ?: false,
            wallpaperSource = safeEnum(prefs[Keys.WALLPAPER_SOURCE], WallpaperSourceType.PRESET),
            selectedPresetId = prefs[Keys.SELECTED_PRESET_ID] ?: "nexus_aurora",
            customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
            wallpaperZoom = prefs[Keys.WALLPAPER_ZOOM] ?: 1.0f,
            wallpaperOffsetX = prefs[Keys.WALLPAPER_OFFSET_X] ?: 0.0f,
            wallpaperOffsetY = prefs[Keys.WALLPAPER_OFFSET_Y] ?: 0.0f,
            postponedUpdateVersion = prefs[Keys.POSTPONED_UPDATE_VERSION] ?: "",
            lastUpdateCheckEpochMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            desktopPageCount = prefs[Keys.DESKTOP_PAGE_COUNT] ?: 2,
            initialSeedDone = prefs[Keys.INITIAL_SEED_DONE] ?: false,
            builtInShortcutsSyncedV2 = prefs[Keys.BUILT_IN_SHORTCUTS_SYNCED_V2] ?: false,
            updateChannel = safeEnum(prefs[Keys.UPDATE_CHANNEL], UpdateChannel.STABLE),
            iconPackStyle = safeEnum(prefs[Keys.ICON_PACK_STYLE], IconPackStyle.SYSTEM),
            animationSpeed = safeEnum(prefs[Keys.ANIMATION_SPEED], AnimationSpeed.NORMAL),
            nexusSearchBaseUrl = prefs[Keys.NEXUS_SEARCH_URL] ?: "http://127.0.0.1:8787",
            nexusAiBaseUrl = prefs[Keys.NEXUS_AI_URL] ?: "http://127.0.0.1:8790",
            aiSaveHistory = prefs[Keys.AI_SAVE_HISTORY] ?: true,
            heyNexusEnabled = prefs[Keys.HEY_NEXUS_ENABLED] ?: false,
            aiVoiceRepliesEnabled = prefs[Keys.AI_VOICE_REPLIES_ENABLED] ?: true,
            aiVoiceRate = prefs[Keys.AI_VOICE_RATE] ?: 1.05f,
            aiContinuousMode = prefs[Keys.AI_CONTINUOUS_MODE] ?: true,
            nexusDesktopHost = prefs[Keys.NEXUS_DESKTOP_HOST] ?: "",
            browserHomeUrl = prefs[Keys.BROWSER_HOME_URL] ?: "https://www.android-x86.org/",
            browserHttpsOnly = prefs[Keys.BROWSER_HTTPS_ONLY] ?: true,
            privacySaveSearchHistory = prefs[Keys.PRIVACY_SAVE_SEARCH_HISTORY] ?: true,
            securityBlockHttpLinks = prefs[Keys.SECURITY_BLOCK_HTTP] ?: true,
            autoBackupReminder = prefs[Keys.AUTO_BACKUP_REMINDER] ?: false,
            lockScreenEnabled = prefs[Keys.LOCK_SCREEN_ENABLED] ?: true,
            lockScreenOnWake = prefs[Keys.LOCK_SCREEN_ON_WAKE] ?: false,
            lockScreenClockStyle = safeEnum(prefs[Keys.LOCK_SCREEN_CLOCK_STYLE], LockScreenClockStyle.GLASS_DISPLAY),
            lockScreenOwnerText = prefs[Keys.LOCK_SCREEN_OWNER_TEXT] ?: "NEXUS OS · Powered by Android",
            lockScreenShowDevicePulse = prefs[Keys.LOCK_SCREEN_SHOW_PULSE] ?: true,
            lockScreenShowQuickActions = prefs[Keys.LOCK_SCREEN_SHOW_QUICK_ACTIONS] ?: true,
            lockScreenPinHash = prefs[Keys.LOCK_SCREEN_PIN_HASH] ?: "",
            lockScreenPinSalt = prefs[Keys.LOCK_SCREEN_PIN_SALT] ?: "",
            lockScreenShortcutSyncedV1 = prefs[Keys.LOCK_SCREEN_SHORTCUT_SYNCED_V1] ?: false
        )
    }

    private inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
