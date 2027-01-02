package com.example.nexus.ai

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.runtime.Immutable
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

enum class MusicAppPreference(val label: String) {
    AUTO("Automático"),
    YOUTUBE_MUSIC("YouTube Music"),
    SPOTIFY("Spotify"),
    YOUTUBE("YouTube")
}

enum class SystemSettingTarget(val label: String, val action: String) {
    WIFI("Wi-Fi", Settings.ACTION_WIFI_SETTINGS),
    BLUETOOTH("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS),
    DISPLAY("Pantalla", Settings.ACTION_DISPLAY_SETTINGS),
    SOUND("Sonido", Settings.ACTION_SOUND_SETTINGS),
    BATTERY("Batería", Settings.ACTION_BATTERY_SAVER_SETTINGS),
    SETTINGS("Ajustes", Settings.ACTION_SETTINGS)
}

@Immutable
data class QuickNoteItem(
    val id: Long,
    val text: String,
    val createdAtMs: Long
)

sealed interface NexusDeviceAction {
    val summaryLabel: String

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val label: String = "Alarma NEXUS",
        val skipUi: Boolean = false
    ) : NexusDeviceAction {
        override val summaryLabel: String
            get() = String.format(Locale.US, "Alarma %02d:%02d · %s", hour, minute, label)
    }

    data class SetTimer(
        val seconds: Int,
        val label: String = "Temporizador NEXUS",
        val skipUi: Boolean = false
    ) : NexusDeviceAction {
        override val summaryLabel: String
            get() {
                val mins = seconds / 60
                val rem = seconds % 60
                val formatted = when {
                    mins > 0 && rem > 0 -> "${mins}m ${rem}s"
                    mins > 0 -> "${mins} min"
                    else -> "${rem}s"
                }
                return "Temporizador $formatted · $label"
            }
    }

    data class PlayMusic(
        val query: String,
        val preferredApp: MusicAppPreference = MusicAppPreference.AUTO
    ) : NexusDeviceAction {
        override val summaryLabel: String
            get() = "Música (${preferredApp.label}): $query"
    }

    data class CreateCalendarEvent(
        val title: String,
        val dateIso: String,
        val time24: String? = null,
        val durationMinutes: Int = 60,
        val allDay: Boolean = false,
        val location: String = "",
        val description: String = ""
    ) : NexusDeviceAction {
        override val summaryLabel: String
            get() = if (time24.isNullOrBlank()) "Calendario $dateIso · $title"
            else "Calendario $dateIso $time24 · $title"
    }

    data class OpenApp(val appQuery: String) : NexusDeviceAction {
        override val summaryLabel: String get() = "Abrir app: $appQuery"
    }

    data class SearchWeb(val query: String) : NexusDeviceAction {
        override val summaryLabel: String get() = "Buscar en web: $query"
    }

    data class SearchYouTube(val query: String) : NexusDeviceAction {
        override val summaryLabel: String get() = "Buscar en YouTube: $query"
    }

    data class OpenSystemSetting(val target: SystemSettingTarget) : NexusDeviceAction {
        override val summaryLabel: String get() = "Abrir ajustes: ${target.label}"
    }

    data class ToggleTorch(val enabled: Boolean? = null) : NexusDeviceAction {
        override val summaryLabel: String
            get() = when (enabled) {
                true -> "Encender linterna"
                false -> "Apagar linterna"
                null -> "Alternar linterna"
            }
    }

    data class SaveQuickNote(val text: String) : NexusDeviceAction {
        override val summaryLabel: String get() = "Guardar nota: $text"
    }

    data class ChangeTheme(val themeMode: ThemeMode) : NexusDeviceAction {
        override val summaryLabel: String get() = "Tema: ${themeMode.label}"
    }

    data class NavigateLauncher(val screen: AppScreen, val label: String) : NexusDeviceAction {
        override val summaryLabel: String get() = "Ir a $label"
    }

    data object LockDevice : NexusDeviceAction {
        override val summaryLabel: String get() = "Bloquear pantalla (NEXUS Lock)"
    }
}

data class ActionExecutionResult(
    val success: Boolean,
    val statusMessage: String,
    val action: NexusDeviceAction
)

object NexusActionParser {
    private const val TAG_PREFIX = "[[NEXUS_ACTION:"
    private const val TAG_SUFFIX = "]]"
    private val ACTION_TAG_REGEX = Regex("\\[\\[NEXUS_ACTION:(\\{[\\s\\S]*?\\})\\]\\]")

    fun stripActionTagForDisplay(rawText: String): String {
        val cleaned = ACTION_TAG_REGEX.replace(rawText, "")
        val partialStart = cleaned.indexOf("[[NEXUS_ACTION")
        val withoutPartial = if (partialStart >= 0) {
            cleaned.substring(0, partialStart)
        } else {
            // Also hide trailing "[" or "[[" while streaming the opening marker
            cleaned.replace(Regex("\\[\\[?N?E?X?U?S?_?A?C?T?I?O?N?:?$"), "")
        }
        return withoutPartial.trimEnd()
    }

    fun extractActionFromResponse(rawText: String): Pair<String, NexusDeviceAction?> {
        val match = ACTION_TAG_REGEX.find(rawText)
        val cleanText = ACTION_TAG_REGEX.replace(rawText, "").trim()
        if (match == null) {
            return cleanText to null
        }
        val jsonBody = match.groupValues.getOrNull(1).orEmpty()
        val parsed = runCatching { JSONObject(jsonBody) }.getOrNull()?.let(::parseActionJson)
        return cleanText to parsed
    }

    fun parseActionJson(json: JSONObject): NexusDeviceAction? {
        val type = json.optString("type", "").trim().lowercase(Locale.ROOT)
        return when (type) {
            "set_alarm", "alarm" -> {
                val hour = json.optInt("hour", -1).takeIf { it in 0..23 } ?: return null
                val minute = json.optInt("minute", 0).coerceIn(0, 59)
                val label = json.optString("label", "Alarma NEXUS").trim().ifEmpty { "Alarma NEXUS" }
                NexusDeviceAction.SetAlarm(hour = hour, minute = minute, label = label)
            }

            "set_timer", "timer" -> {
                val secondsRaw = json.optInt("seconds", -1)
                val minutesRaw = json.optInt("minutes", 0)
                val totalSeconds = when {
                    secondsRaw > 0 -> secondsRaw
                    minutesRaw > 0 -> minutesRaw * 60
                    else -> 0
                }
                if (totalSeconds <= 0) return null
                val label = json.optString("label", "Temporizador NEXUS").trim().ifEmpty { "Temporizador NEXUS" }
                NexusDeviceAction.SetTimer(seconds = totalSeconds.coerceAtMost(86_400), label = label)
            }

            "play_music", "music" -> {
                val query = json.optString("query", "").trim()
                if (query.isBlank()) return null
                val appRaw = json.optString("app", "auto").trim().lowercase(Locale.ROOT)
                val pref = when {
                    appRaw.contains("spotify") -> MusicAppPreference.SPOTIFY
                    appRaw.contains("youtube_music") || appRaw.contains("ytmusic") || appRaw.contains("yt_music") ->
                        MusicAppPreference.YOUTUBE_MUSIC
                    appRaw == "youtube" -> MusicAppPreference.YOUTUBE
                    else -> MusicAppPreference.AUTO
                }
                NexusDeviceAction.PlayMusic(query = query, preferredApp = pref)
            }

            "create_calendar_event", "calendar", "add_calendar" -> {
                val title = json.optString("title", "Evento NEXUS").trim().ifEmpty { "Evento NEXUS" }
                val dateIso = json.optString("date", "").trim()
                if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateIso)) return null
                val time24 = json.optString("time", "").trim().takeIf {
                    Regex("^\\d{1,2}:\\d{2}$").matches(it)
                }
                val duration = json.optInt("durationMinutes", 60).coerceIn(15, 720)
                val allDay = json.optBoolean("allDay", time24 == null)
                val location = json.optString("location", "").trim()
                val description = json.optString("description", "").trim()
                NexusDeviceAction.CreateCalendarEvent(
                    title = title,
                    dateIso = dateIso,
                    time24 = time24,
                    durationMinutes = duration,
                    allDay = allDay,
                    location = location,
                    description = description
                )
            }

            "open_app" -> {
                val app = json.optString("app", "").trim()
                if (app.isBlank()) null else NexusDeviceAction.OpenApp(app)
            }

            "search_web" -> {
                val query = json.optString("query", "").trim()
                if (query.isBlank()) null else NexusDeviceAction.SearchWeb(query)
            }

            "search_youtube" -> {
                val query = json.optString("query", "").trim()
                if (query.isBlank()) null else NexusDeviceAction.SearchYouTube(query)
            }

            "open_system_setting" -> {
                val setting = json.optString("setting", "").trim().lowercase(Locale.ROOT)
                val target = when (setting) {
                    "wifi", "wi-fi" -> SystemSettingTarget.WIFI
                    "bluetooth" -> SystemSettingTarget.BLUETOOTH
                    "display", "pantalla", "brillo" -> SystemSettingTarget.DISPLAY
                    "sound", "sonido", "volumen" -> SystemSettingTarget.SOUND
                    "battery", "bateria", "batería" -> SystemSettingTarget.BATTERY
                    else -> SystemSettingTarget.SETTINGS
                }
                NexusDeviceAction.OpenSystemSetting(target)
            }

            "toggle_torch", "flashlight" -> {
                val enabled = if (json.has("enabled") && !json.isNull("enabled")) {
                    json.optBoolean("enabled")
                } else {
                    null
                }
                NexusDeviceAction.ToggleTorch(enabled)
            }

            "save_note", "create_note" -> {
                val text = json.optString("text", "").trim()
                if (text.isBlank()) null else NexusDeviceAction.SaveQuickNote(text)
            }

            "change_theme" -> {
                when (json.optString("theme", "").trim().lowercase(Locale.ROOT)) {
                    "dark", "oscuro" -> NexusDeviceAction.ChangeTheme(ThemeMode.DARK)
                    "light", "claro" -> NexusDeviceAction.ChangeTheme(ThemeMode.LIGHT)
                    "system", "sistema" -> NexusDeviceAction.ChangeTheme(ThemeMode.SYSTEM)
                    else -> null
                }
            }

            "navigate_launcher" -> {
                when (json.optString("screen", "").trim().lowercase(Locale.ROOT)) {
                    "settings", "ajustes" -> NexusDeviceAction.NavigateLauncher(AppScreen.SETTINGS, "NEXUS Settings")
                    "apps", "apps_manager" -> NexusDeviceAction.NavigateLauncher(AppScreen.APPS_MANAGER, "NEXUS Apps")
                    "wallpapers", "wallpaper" -> NexusDeviceAction.NavigateLauncher(AppScreen.WALLPAPER_MANAGER, "Wallpapers")
                    "updater", "updates", "actualizaciones" -> NexusDeviceAction.NavigateLauncher(AppScreen.UPDATE_CENTER, "Update Center")
                    "store", "nexus_store" -> NexusDeviceAction.NavigateLauncher(AppScreen.NEXUS_STORE, "NEXUS Store")
                    "ecosystem", "browser" -> NexusDeviceAction.NavigateLauncher(AppScreen.ECOSYSTEM, "NEXUS Ecosystem")
                    "desktop", "desktop_mode" -> NexusDeviceAction.NavigateLauncher(AppScreen.DESKTOP_MODE_INFO, "Desktop Mode")
                    else -> null
                }
            }

            "lock_device", "lock_screen" -> NexusDeviceAction.LockDevice
            else -> null
        }
    }

    /**
     * Lightweight deterministic backup parser for common Spanish voice commands
     * when using local rules mode or if the model omits a tag.
     */
    fun parseDeterministicAction(rawInput: String): NexusDeviceAction? {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)

        // 1. Alarm: "alarma a las 7:30", "despertador a las 6", "alarma a las 8 de la noche"
        if (lower.contains("alarma") || lower.contains("despertador")) {
            val timeMatch = Regex("(?:a las|para las|las)?\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|de la mañana|de la tarde|de la noche)?")
                .find(lower)
            if (timeMatch != null) {
                var hour = timeMatch.groupValues[1].toIntOrNull() ?: -1
                val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
                val meridiem = timeMatch.groupValues[3]
                if ((meridiem.contains("pm") || meridiem.contains("tarde") || meridiem.contains("noche")) && hour in 1..11) {
                    hour += 12
                } else if ((meridiem.contains("am") || meridiem.contains("mañana")) && hour == 12) {
                    hour = 0
                }
                if (hour in 0..23 && minute in 0..59) {
                    return NexusDeviceAction.SetAlarm(hour = hour, minute = minute, label = "Alarma NEXUS")
                }
            }
        }

        // 2. Timer: "temporizador de 5 minutos", "timer de 30 segundos", "cronómetro 10 min"
        if (lower.contains("temporizador") || lower.contains("timer") || lower.contains("cuenta regresiva")) {
            val numMatch = Regex("(\\d+)\\s*(hora|horas|h|minuto|minutos|min|m|segundo|segundos|seg|s)\\b").find(lower)
            if (numMatch != null) {
                val amount = numMatch.groupValues[1].toIntOrNull() ?: 0
                val unit = numMatch.groupValues[2]
                val seconds = when {
                    unit.startsWith("h") -> amount * 3600
                    unit.startsWith("m") -> amount * 60
                    else -> amount
                }
                if (seconds > 0) {
                    return NexusDeviceAction.SetTimer(seconds = seconds.coerceAtMost(86_400))
                }
            }
        }

        // 3. Music: "pon música de ...", "reproduce ... en spotify / youtube music"
        val musicTrigger = Regex("^(?:pon|reproduce|escuchar|toca|ponme|abre música de)\\s+(.+)$").find(lower)
        if (musicTrigger != null || lower.contains("youtube music") || lower.contains("spotify")) {
            val pref = when {
                lower.contains("spotify") -> MusicAppPreference.SPOTIFY
                lower.contains("youtube music") || lower.contains("yt music") -> MusicAppPreference.YOUTUBE_MUSIC
                else -> MusicAppPreference.AUTO
            }
            val matchedRange = musicTrigger?.groups?.get(1)?.range
            val sliced = if (matchedRange != null) text.substring(matchedRange.first, matchedRange.last + 1) else text
            val rawQuery = sliced
                .replace(Regex("(?i)\\b(en\\s+spotify|en\\s+youtube\\s+music|en\\s+yt\\s+music|spotify|youtube\\s+music|música|musica|canción|cancion)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (rawQuery.isNotBlank()) {
                return NexusDeviceAction.PlayMusic(query = rawQuery, preferredApp = pref)
            }
        }

        // 4. Flashlight
        if (lower.contains("linterna") || lower.contains("flash")) {
            val enabled = when {
                lower.contains("apaga") || lower.contains("desactiva") -> false
                lower.contains("prende") || lower.contains("enciende") || lower.contains("activa") -> true
                else -> null
            }
            return NexusDeviceAction.ToggleTorch(enabled)
        }

        // 5. Lock screen
        if (lower.contains("bloquea la pantalla") || lower.contains("bloquear pantalla")) {
            return NexusDeviceAction.LockDevice
        }

        // 6. Theme & Launcher screens (existing NexusAiClient compatibility)
        val local = NexusAiClient.parseLocalAction(rawInput)
        if (local?.themeMode != null) {
            return NexusDeviceAction.ChangeTheme(local.themeMode)
        }
        if (local?.targetScreen != null) {
            return NexusDeviceAction.NavigateLauncher(local.targetScreen, local.label)
        }

        return null
    }
}

object NexusQuickNotesStore {
    private const val PREFS_NAME = "nexus_ai_quick_notes"
    private const val KEY_NOTES = "notes_json"

    fun getNotes(context: Context): List<QuickNoteItem> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_NOTES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        add(
                            QuickNoteItem(
                                id = obj.optLong("id", System.nanoTime()),
                                text = text,
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addNote(context: Context, noteText: String): List<QuickNoteItem> {
        val clean = noteText.trim()
        if (clean.isBlank()) return getNotes(context)
        val updated = (listOf(
            QuickNoteItem(
                id = System.nanoTime(),
                text = clean,
                createdAtMs = System.currentTimeMillis()
            )
        ) + getNotes(context)).take(25)
        saveNotes(context, updated)
        return updated
    }

    fun deleteNote(context: Context, id: Long): List<QuickNoteItem> {
        val updated = getNotes(context).filterNot { it.id == id }
        saveNotes(context, updated)
        return updated
    }

    private fun saveNotes(context: Context, notes: List<QuickNoteItem>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("text", n.text)
                    .put("createdAtMs", n.createdAtMs)
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_NOTES, arr.toString())
            .apply()
    }
}

object NexusActionExecutor {
    const val PKG_YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
    const val PKG_SPOTIFY = "com.spotify.music"
    const val PKG_YOUTUBE = "com.google.android.youtube"

    private var torchState = false

    fun execute(
        context: Context,
        action: NexusDeviceAction,
        installedApps: List<InstalledApp>,
        onNavigate: (AppScreen) -> Unit,
        onChangeTheme: (ThemeMode) -> Unit,
        onLockScreen: () -> Unit,
        onNotesUpdated: (List<QuickNoteItem>) -> Unit = {}
    ): ActionExecutionResult {
        return when (action) {
            is NexusDeviceAction.SetAlarm -> executeSetAlarm(context, action)
            is NexusDeviceAction.SetTimer -> executeSetTimer(context, action)
            is NexusDeviceAction.PlayMusic -> executePlayMusic(context, action)
            is NexusDeviceAction.CreateCalendarEvent -> executeCalendarEvent(context, action)
            is NexusDeviceAction.OpenApp -> executeOpenApp(context, action, installedApps)
            is NexusDeviceAction.SearchWeb -> executeSearchWeb(context, action)
            is NexusDeviceAction.SearchYouTube -> executeSearchYouTube(context, action)
            is NexusDeviceAction.OpenSystemSetting -> executeOpenSetting(context, action)
            is NexusDeviceAction.ToggleTorch -> executeToggleTorch(context, action)
            is NexusDeviceAction.SaveQuickNote -> {
                val updated = NexusQuickNotesStore.addNote(context, action.text)
                onNotesUpdated(updated)
                ActionExecutionResult(true, "Nota guardada en NEXUS.AI.", action)
            }
            is NexusDeviceAction.ChangeTheme -> {
                onChangeTheme(action.themeMode)
                ActionExecutionResult(true, "Tema cambiado a ${action.themeMode.label}.", action)
            }
            is NexusDeviceAction.NavigateLauncher -> {
                onNavigate(action.screen)
                ActionExecutionResult(true, "Abriendo ${action.label}.", action)
            }
            is NexusDeviceAction.LockDevice -> {
                onLockScreen()
                ActionExecutionResult(true, "Pantalla bloqueada con NEXUS Lock.", action)
            }
        }
    }

    private fun executeSetAlarm(context: Context, action: NexusDeviceAction.SetAlarm): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, action.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, action.skipUi)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        return if (launched) {
            ActionExecutionResult(
                true,
                String.format(Locale.US, "Alarma configurada para las %02d:%02d.", action.hour, action.minute),
                action
            )
        } else {
            ActionExecutionResult(false, "No se encontró una app de Reloj/Alarma compatible.", action)
        }
    }

    private fun executeSetTimer(context: Context, action: NexusDeviceAction.SetTimer): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, action.skipUi)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        return if (launched) {
            ActionExecutionResult(true, "Temporizador iniciado (${action.summaryLabel}).", action)
        } else {
            ActionExecutionResult(false, "No se encontró una app de Reloj compatible para temporizadores.", action)
        }
    }

    private fun executePlayMusic(context: Context, action: NexusDeviceAction.PlayMusic): ActionExecutionResult {
        val pm = context.packageManager
        val hasYtMusic = isPackageInstalled(pm, PKG_YOUTUBE_MUSIC)
        val hasSpotify = isPackageInstalled(pm, PKG_SPOTIFY)
        val hasYouTube = isPackageInstalled(pm, PKG_YOUTUBE)

        val candidates = when (action.preferredApp) {
            MusicAppPreference.YOUTUBE_MUSIC -> listOfNotNull(
                PKG_YOUTUBE_MUSIC.takeIf { hasYtMusic },
                PKG_SPOTIFY.takeIf { hasSpotify }
            )
            MusicAppPreference.SPOTIFY -> listOfNotNull(
                PKG_SPOTIFY.takeIf { hasSpotify },
                PKG_YOUTUBE_MUSIC.takeIf { hasYtMusic }
            )
            MusicAppPreference.YOUTUBE -> listOfNotNull(
                PKG_YOUTUBE.takeIf { hasYouTube },
                PKG_YOUTUBE_MUSIC.takeIf { hasYtMusic }
            )
            MusicAppPreference.AUTO -> listOfNotNull(
                PKG_YOUTUBE_MUSIC.takeIf { hasYtMusic },
                PKG_SPOTIFY.takeIf { hasSpotify },
                PKG_YOUTUBE.takeIf { hasYouTube }
            )
        }

        for (pkg in candidates) {
            // 1. Standard Android Media Play From Search directly into the target music app
            val searchPlayIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                setPackage(pkg)
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(SearchManager.QUERY, action.query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, searchPlayIntent)) {
                val appLabel = friendlyMusicName(pkg)
                return ActionExecutionResult(true, "Reproduciendo \"${action.query}\" en $appLabel.", action)
            }

            // 2. App-specific deep links if MEDIA_PLAY_FROM_SEARCH isn't exported on a custom build
            val deepLinkIntent = when (pkg) {
                PKG_SPOTIFY -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("spotify:search:${Uri.encode(action.query)}")
                ).apply {
                    setPackage(PKG_SPOTIFY)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                PKG_YOUTUBE_MUSIC -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://music.youtube.com/search?q=${Uri.encode(action.query)}")
                ).apply {
                    setPackage(PKG_YOUTUBE_MUSIC)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                PKG_YOUTUBE -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(action.query)}")
                ).apply {
                    setPackage(PKG_YOUTUBE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                else -> null
            }
            if (deepLinkIntent != null && tryStartActivity(context, deepLinkIntent)) {
                val appLabel = friendlyMusicName(pkg)
                return ActionExecutionResult(true, "Abriendo \"${action.query}\" en $appLabel.", action)
            }

            // 3. Fallback to launching the installed music app directly
            val launchIntent = pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null && tryStartActivity(context, launchIntent)) {
                val appLabel = friendlyMusicName(pkg)
                return ActionExecutionResult(true, "Abriendo $appLabel para \"${action.query}\".", action)
            }
        }

        // 4. Generic system music player search
        val genericPlay = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(SearchManager.QUERY, action.query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStartActivity(context, genericPlay)) {
            return ActionExecutionResult(true, "Buscando \"${action.query}\" en tu reproductor de música.", action)
        }

        // 5. Fallback to YouTube Music web in browser
        val webFallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://music.youtube.com/search?q=${Uri.encode(action.query)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStartActivity(context, webFallback)) {
            ActionExecutionResult(true, "Abriendo YouTube Music Web para \"${action.query}\".", action)
        } else {
            ActionExecutionResult(false, "No se encontró YouTube Music, Spotify ni navegador instalado.", action)
        }
    }

    private fun executeCalendarEvent(
        context: Context,
        action: NexusDeviceAction.CreateCalendarEvent
    ): ActionExecutionResult {
        val parts = action.dateIso.split("-")
        if (parts.size != 3) {
            return ActionExecutionResult(false, "Fecha inválida (${action.dateIso}).", action)
        }
        val year = parts[0].toIntOrNull() ?: return ActionExecutionResult(false, "Año inválido.", action)
        val month = (parts[1].toIntOrNull() ?: return ActionExecutionResult(false, "Mes inválido.", action)) - 1
        val day = parts[2].toIntOrNull() ?: return ActionExecutionResult(false, "Día inválido.", action)

        val cal = Calendar.getInstance()
        val timeParts = action.time24?.split(":")
        val hour = timeParts?.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
        val minute = timeParts?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        cal.set(year, month, day, hour, minute, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startMs = cal.timeInMillis
        val endMs = startMs + action.durationMinutes * 60_000L

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, action.title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, action.allDay)
            if (action.location.isNotBlank()) {
                putExtra(CalendarContract.Events.EVENT_LOCATION, action.location)
            }
            if (action.description.isNotBlank()) {
                putExtra(CalendarContract.Events.DESCRIPTION, action.description)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return if (tryStartActivity(context, intent)) {
            ActionExecutionResult(true, "Calendario abierto para guardar \"${action.title}\" (${action.dateIso}).", action)
        } else {
            ActionExecutionResult(false, "No hay una app de Calendario instalada en este dispositivo.", action)
        }
    }

    private fun executeOpenApp(
        context: Context,
        action: NexusDeviceAction.OpenApp,
        installedApps: List<InstalledApp>
    ): ActionExecutionResult {
        val needle = normalizeText(action.appQuery)
        val best = installedApps.firstOrNull {
            normalizeText(it.label) == needle || normalizeText(it.packageName) == needle
        } ?: installedApps.firstOrNull {
            normalizeText(it.label).contains(needle) || needle.contains(normalizeText(it.label))
        }

        if (best != null) {
            val intent = context.packageManager.getLaunchIntentForPackage(best.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            if (intent != null && tryStartActivity(context, intent)) {
                return ActionExecutionResult(true, "Abriendo ${best.label}.", action)
            }
        }
        return ActionExecutionResult(false, "No encontré la aplicación \"${action.appQuery}\" instalada.", action)
    }

    private fun executeSearchWeb(context: Context, action: NexusDeviceAction.SearchWeb): ActionExecutionResult {
        val url = "https://www.google.com/search?q=${Uri.encode(action.query)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStartActivity(context, intent)) {
            ActionExecutionResult(true, "Buscando \"${action.query}\" en la web.", action)
        } else {
            ActionExecutionResult(false, "No hay navegador disponible para abrir la búsqueda.", action)
        }
    }

    private fun executeSearchYouTube(context: Context, action: NexusDeviceAction.SearchYouTube): ActionExecutionResult {
        val url = "https://www.youtube.com/results?search_query=${Uri.encode(action.query)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStartActivity(context, intent)) {
            ActionExecutionResult(true, "Abriendo YouTube para \"${action.query}\".", action)
        } else {
            ActionExecutionResult(false, "No se pudo abrir YouTube ni el navegador.", action)
        }
    }

    private fun executeOpenSetting(context: Context, action: NexusDeviceAction.OpenSystemSetting): ActionExecutionResult {
        val intent = Intent(action.target.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStartActivity(context, intent)) {
            ActionExecutionResult(true, "Ajustes de ${action.target.label} abiertos.", action)
        } else {
            val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (tryStartActivity(context, fallback)) {
                ActionExecutionResult(true, "Ajustes del sistema abiertos.", action)
            } else {
                ActionExecutionResult(false, "No se pudo abrir Ajustes del sistema.", action)
            }
        }
    }

    private fun executeToggleTorch(context: Context, action: NexusDeviceAction.ToggleTorch): ActionExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ActionExecutionResult(false, "Servicio de cámara no disponible.", action)
        return runCatching {
            val flashCameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (flashCameraId == null) {
                return ActionExecutionResult(false, "Este dispositivo o VM no tiene flash/linterna física.", action)
            }
            val next = action.enabled ?: !torchState
            cm.setTorchMode(flashCameraId, next)
            torchState = next
            ActionExecutionResult(
                true,
                if (next) "Linterna encendida." else "Linterna apagada.",
                action
            )
        }.getOrElse {
            ActionExecutionResult(false, "No se pudo controlar la linterna: ${it.localizedMessage ?: ""}", action)
        }
    }

    private fun friendlyMusicName(pkg: String): String = when (pkg) {
        PKG_YOUTUBE_MUSIC -> "YouTube Music"
        PKG_SPOTIFY -> "Spotify"
        PKG_YOUTUBE -> "YouTube"
        else -> pkg
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        }.getOrDefault(false)
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private fun normalizeText(raw: String): String {
        val nfd = Normalizer.normalize(raw.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
