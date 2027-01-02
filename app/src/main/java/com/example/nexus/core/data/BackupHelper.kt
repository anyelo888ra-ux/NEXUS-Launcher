package com.example.nexus.core.data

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
import org.json.JSONObject

/**
 * Serializa y restaura preferencias de NEXUS Launcher en formato JSON portable
 * (compatible con Android Storage Access Framework sin permisos amplios de almacenamiento).
 */
object SettingsBackupCodec {

    private const val BACKUP_VERSION = 1

    fun encode(settings: LauncherSettings): String {
        val root = JSONObject()
        root.put("backupVersion", BACKUP_VERSION)
        root.put("app", "NEXUS Launcher")
        root.put("exportedAtEpochMs", System.currentTimeMillis())

        val data = JSONObject()
        data.put("themeMode", settings.themeMode.name)
        data.put("accentPreset", settings.accentPreset.name)
        data.put("dynamicColor", settings.dynamicColor)
        data.put("iconShape", settings.iconShape.name)
        data.put("iconPackStyle", settings.iconPackStyle.name)
        data.put("animationSpeed", settings.animationSpeed.name)
        data.put("surfaceTransparency", settings.surfaceTransparency.toDouble())
        data.put("clockStyle", settings.clockStyle.name)
        data.put("showSearchBar", settings.showSearchBar)
        data.put("showAppLabels", settings.showAppLabels)
        data.put("showDate", settings.showDate)
        data.put("use24HourClock", settings.use24HourClock)
        data.put("phoneColumns", settings.phoneColumns)
        data.put("tabletColumns", settings.tabletColumns)
        data.put("iconSizeDp", settings.iconSizeDp)
        data.put("labelSizeSp", settings.labelSizeSp)
        data.put("gridSpacingDp", settings.gridSpacingDp)
        data.put("layoutProfile", settings.layoutProfile.name)
        data.put("desktopPageCount", settings.desktopPageCount)
        data.put("showDock", settings.showDock)
        data.put("dockMaxApps", settings.dockMaxApps)
        data.put("dockStyle", settings.dockStyle.name)
        data.put("dockOpacity", settings.dockOpacity.toDouble())
        data.put("dockIconSizeDp", settings.dockIconSizeDp)
        data.put("dockPosition", settings.dockPosition.name)
        data.put("drawerSortOrder", settings.drawerSortOrder.name)
        data.put("showDrawerCategories", settings.showDrawerCategories)
        data.put("showFavoritesStrip", settings.showFavoritesStrip)
        data.put("swipeUpAction", settings.swipeUpAction.name)
        data.put("swipeDownAction", settings.swipeDownAction.name)
        data.put("doubleTapAction", settings.doubleTapAction.name)
        data.put("longPressAction", settings.longPressAction.name)
        data.put("reducedAnimations", settings.reducedAnimations)
        data.put("lightweightMode", settings.lightweightMode)
        data.put("lowMemoryIcons", settings.lowMemoryIcons)
        data.put("autoCheckUpdates", settings.autoCheckUpdates)
        data.put("updateChannel", settings.updateChannel.name)
        data.put("nexusSearchBaseUrl", settings.nexusSearchBaseUrl)
        data.put("nexusAiBaseUrl", settings.nexusAiBaseUrl)
        data.put("aiSaveHistory", settings.aiSaveHistory)
        data.put("heyNexusEnabled", settings.heyNexusEnabled)
        data.put("aiVoiceRepliesEnabled", settings.aiVoiceRepliesEnabled)
        data.put("aiVoiceRate", settings.aiVoiceRate.toDouble())
        data.put("aiContinuousMode", settings.aiContinuousMode)
        data.put("nexusDesktopHost", settings.nexusDesktopHost)
        data.put("browserHomeUrl", settings.browserHomeUrl)
        data.put("browserHttpsOnly", settings.browserHttpsOnly)
        data.put("privacySaveSearchHistory", settings.privacySaveSearchHistory)
        data.put("securityBlockHttpLinks", settings.securityBlockHttpLinks)
        data.put("autoBackupReminder", settings.autoBackupReminder)
        data.put("lockScreenEnabled", settings.lockScreenEnabled)
        data.put("lockScreenOnWake", settings.lockScreenOnWake)
        data.put("lockScreenClockStyle", settings.lockScreenClockStyle.name)
        data.put("lockScreenOwnerText", settings.lockScreenOwnerText)
        data.put("lockScreenShowDevicePulse", settings.lockScreenShowDevicePulse)
        data.put("lockScreenShowQuickActions", settings.lockScreenShowQuickActions)
        root.put("settings", data)
        return root.toString(2)
    }

    fun decode(jsonRaw: String, base: LauncherSettings = LauncherSettings()): Result<LauncherSettings> =
        runCatching {
            val root = JSONObject(jsonRaw)
            val data = root.optJSONObject("settings")
                ?: throw IllegalArgumentException("El archivo no contiene un objeto 'settings' válido.")

            fun <T : Enum<T>> enumOr(key: String, fallback: T, values: Array<T>): T {
                val raw = data.optString(key, fallback.name)
                return values.firstOrNull { it.name == raw } ?: fallback
            }

            base.copy(
                themeMode = enumOr("themeMode", base.themeMode, ThemeMode.entries.toTypedArray()),
                accentPreset = enumOr("accentPreset", base.accentPreset, AccentPreset.entries.toTypedArray()),
                dynamicColor = data.optBoolean("dynamicColor", base.dynamicColor),
                iconShape = enumOr("iconShape", base.iconShape, IconShapePreset.entries.toTypedArray()),
                iconPackStyle = enumOr("iconPackStyle", base.iconPackStyle, IconPackStyle.entries.toTypedArray()),
                animationSpeed = enumOr("animationSpeed", base.animationSpeed, AnimationSpeed.entries.toTypedArray()),
                surfaceTransparency = data.optDouble("surfaceTransparency", base.surfaceTransparency.toDouble()).toFloat().coerceIn(0.45f, 0.95f),
                clockStyle = enumOr("clockStyle", base.clockStyle, ClockStyle.entries.toTypedArray()),
                showSearchBar = data.optBoolean("showSearchBar", base.showSearchBar),
                showAppLabels = data.optBoolean("showAppLabels", base.showAppLabels),
                showDate = data.optBoolean("showDate", base.showDate),
                use24HourClock = data.optBoolean("use24HourClock", base.use24HourClock),
                phoneColumns = data.optInt("phoneColumns", base.phoneColumns).coerceIn(3, 6),
                tabletColumns = data.optInt("tabletColumns", base.tabletColumns).coerceIn(4, 8),
                iconSizeDp = data.optInt("iconSizeDp", base.iconSizeDp).coerceIn(42, 68),
                labelSizeSp = data.optInt("labelSizeSp", base.labelSizeSp).coerceIn(10, 16),
                gridSpacingDp = data.optInt("gridSpacingDp", base.gridSpacingDp).coerceIn(4, 24),
                layoutProfile = enumOr("layoutProfile", base.layoutProfile, LayoutProfile.entries.toTypedArray()),
                desktopPageCount = data.optInt("desktopPageCount", base.desktopPageCount).coerceIn(1, 5),
                showDock = data.optBoolean("showDock", base.showDock),
                dockMaxApps = data.optInt("dockMaxApps", base.dockMaxApps).coerceIn(3, 6),
                dockStyle = enumOr("dockStyle", base.dockStyle, DockStyle.entries.toTypedArray()),
                dockOpacity = data.optDouble("dockOpacity", base.dockOpacity.toDouble()).toFloat().coerceIn(0.35f, 1.0f),
                dockIconSizeDp = data.optInt("dockIconSizeDp", base.dockIconSizeDp).coerceIn(40, 62),
                dockPosition = enumOr("dockPosition", base.dockPosition, DockPosition.entries.toTypedArray()),
                drawerSortOrder = enumOr("drawerSortOrder", base.drawerSortOrder, DrawerSortOrder.entries.toTypedArray()),
                showDrawerCategories = data.optBoolean("showDrawerCategories", base.showDrawerCategories),
                showFavoritesStrip = data.optBoolean("showFavoritesStrip", base.showFavoritesStrip),
                swipeUpAction = enumOr("swipeUpAction", base.swipeUpAction, GestureAction.entries.toTypedArray()),
                swipeDownAction = enumOr("swipeDownAction", base.swipeDownAction, GestureAction.entries.toTypedArray()),
                doubleTapAction = enumOr("doubleTapAction", base.doubleTapAction, GestureAction.entries.toTypedArray()),
                longPressAction = enumOr("longPressAction", base.longPressAction, GestureAction.entries.toTypedArray()),
                reducedAnimations = data.optBoolean("reducedAnimations", base.reducedAnimations),
                lightweightMode = data.optBoolean("lightweightMode", base.lightweightMode),
                lowMemoryIcons = data.optBoolean("lowMemoryIcons", base.lowMemoryIcons),
                autoCheckUpdates = data.optBoolean("autoCheckUpdates", base.autoCheckUpdates),
                updateChannel = enumOr("updateChannel", base.updateChannel, UpdateChannel.entries.toTypedArray()),
                nexusSearchBaseUrl = data.optString("nexusSearchBaseUrl", base.nexusSearchBaseUrl),
                nexusAiBaseUrl = data.optString("nexusAiBaseUrl", base.nexusAiBaseUrl),
                aiSaveHistory = data.optBoolean("aiSaveHistory", base.aiSaveHistory),
                heyNexusEnabled = data.optBoolean("heyNexusEnabled", base.heyNexusEnabled),
                aiVoiceRepliesEnabled = data.optBoolean("aiVoiceRepliesEnabled", base.aiVoiceRepliesEnabled),
                aiVoiceRate = data.optDouble("aiVoiceRate", base.aiVoiceRate.toDouble()).toFloat().coerceIn(0.7f, 1.5f),
                aiContinuousMode = data.optBoolean("aiContinuousMode", base.aiContinuousMode),
                nexusDesktopHost = data.optString("nexusDesktopHost", base.nexusDesktopHost),
                browserHomeUrl = data.optString("browserHomeUrl", base.browserHomeUrl),
                browserHttpsOnly = data.optBoolean("browserHttpsOnly", base.browserHttpsOnly),
                privacySaveSearchHistory = data.optBoolean("privacySaveSearchHistory", base.privacySaveSearchHistory),
                securityBlockHttpLinks = data.optBoolean("securityBlockHttpLinks", base.securityBlockHttpLinks),
                autoBackupReminder = data.optBoolean("autoBackupReminder", base.autoBackupReminder),
                lockScreenEnabled = data.optBoolean("lockScreenEnabled", base.lockScreenEnabled),
                lockScreenOnWake = data.optBoolean("lockScreenOnWake", base.lockScreenOnWake),
                lockScreenClockStyle = enumOr("lockScreenClockStyle", base.lockScreenClockStyle, LockScreenClockStyle.entries.toTypedArray()),
                lockScreenOwnerText = data.optString("lockScreenOwnerText", base.lockScreenOwnerText).take(64),
                lockScreenShowDevicePulse = data.optBoolean("lockScreenShowDevicePulse", base.lockScreenShowDevicePulse),
                lockScreenShowQuickActions = data.optBoolean("lockScreenShowQuickActions", base.lockScreenShowQuickActions)
            )
        }
}
