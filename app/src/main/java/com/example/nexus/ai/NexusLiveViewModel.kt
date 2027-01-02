package com.example.nexus.ai

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.ThemeMode
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "NexusLiveViewModel"

sealed interface LiveOrbState {
    data object Idle : LiveOrbState
    data class Listening(val partialTranscript: String) : LiveOrbState
    data class Thinking(val userPrompt: String) : LiveOrbState
    data class Speaking(val text: String, val model: String) : LiveOrbState
    data class Error(val message: String) : LiveOrbState
}

enum class AiBackendMode(val label: String) {
    GEMINI_FIREBASE("Gemini Real"),
    LOCAL_SERVER("AI Core Local")
}

class NexusLiveViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val geminiRepo = NexusGeminiRepository(appContext)
    private val geminiHistory = mutableListOf<Content>()
    private var activeRequestJob: Job? = null
    private val sessionId = "nexus_live_${System.currentTimeMillis()}"

    private val _backendMode = MutableStateFlow(AiBackendMode.GEMINI_FIREBASE)
    val backendMode: StateFlow<AiBackendMode> = _backendMode.asStateFlow()

    private val _orbState = MutableStateFlow<LiveOrbState>(LiveOrbState.Idle)
    val orbState: StateFlow<LiveOrbState> = _orbState.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            AiChatMessage(
                id = 1L,
                fromUser = false,
                text = "¡Listo! Soy NEXUS.AI Live con Gemini real. Pídeme poner alarmas, temporizadores, música en YouTube Music o Spotify, agendar días en tu calendario, abrir apps, guardar notas o ver tu cámara y pantalla.",
                badge = "Gemini Real · ${NexusGeminiRepository.DISPLAY_PRIMARY_MODEL}"
            )
        )
    )
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _activeModelName = MutableStateFlow(NexusGeminiRepository.DISPLAY_PRIMARY_MODEL)
    val activeModelName: StateFlow<String> = _activeModelName.asStateFlow()

    private val _micRms = MutableStateFlow(0f)
    val micRms: StateFlow<Float> = _micRms.asStateFlow()

    private val _isCameraActive = MutableStateFlow(false)
    val isCameraActive: StateFlow<Boolean> = _isCameraActive.asStateFlow()

    private val _useFrontCamera = MutableStateFlow(false)
    val useFrontCamera: StateFlow<Boolean> = _useFrontCamera.asStateFlow()

    private val _latestCameraFrame = MutableStateFlow<Bitmap?>(null)
    val latestCameraFrame: StateFlow<Bitmap?> = _latestCameraFrame.asStateFlow()

    private val _quickNotes = MutableStateFlow(NexusQuickNotesStore.getNotes(appContext))
    val quickNotes: StateFlow<List<QuickNoteItem>> = _quickNotes.asStateFlow()

    private val _lastActionBanner = MutableStateFlow<ActionExecutionResult?>(null)
    val lastActionBanner: StateFlow<ActionExecutionResult?> = _lastActionBanner.asStateFlow()

    private val _localServerStatus = MutableStateFlow(
        AiServerStatus(
            online = false,
            provider = "firebase-ai-logic",
            model = NexusGeminiRepository.DISPLAY_PRIMARY_MODEL,
            isGenerativeAi = true,
            notice = "Gemini real activo mediante Firebase AI Logic (sin API key en cliente, filtros de seguridad estándar)."
        )
    )
    val localServerStatus: StateFlow<AiServerStatus> = _localServerStatus.asStateFlow()

    fun setBackendMode(mode: AiBackendMode) {
        _backendMode.value = mode
    }

    fun setMicRms(level: Float) {
        _micRms.value = level.coerceIn(0f, 1f)
    }

    fun setListening(listening: Boolean, partial: String = "") {
        if (listening) {
            _orbState.value = LiveOrbState.Listening(partial)
        } else if (_orbState.value is LiveOrbState.Listening) {
            _orbState.value = LiveOrbState.Idle
        }
    }

    fun setPartialTranscript(text: String) {
        _orbState.value = LiveOrbState.Listening(text)
    }

    fun setSpeaking(speaking: Boolean, spokenText: String = "") {
        if (speaking) {
            _orbState.value = LiveOrbState.Speaking(
                text = spokenText.ifBlank { (_orbState.value as? LiveOrbState.Speaking)?.text.orEmpty() },
                model = _activeModelName.value
            )
        } else if (_orbState.value is LiveOrbState.Speaking) {
            _orbState.value = LiveOrbState.Idle
        }
    }

    fun setError(message: String) {
        _orbState.value = LiveOrbState.Error(message)
    }

    fun clearError() {
        if (_orbState.value is LiveOrbState.Error) {
            _orbState.value = LiveOrbState.Idle
        }
    }

    fun dismissActionBanner() {
        _lastActionBanner.value = null
    }

    fun toggleCamera(active: Boolean) {
        _isCameraActive.value = active
        if (!active) {
            _latestCameraFrame.value = null
        }
    }

    fun flipCamera() {
        _useFrontCamera.value = !_useFrontCamera.value
    }

    fun updateCameraFrame(bitmap: Bitmap) {
        _latestCameraFrame.value = bitmap
    }

    fun addQuickNote(text: String) {
        _quickNotes.value = NexusQuickNotesStore.addNote(appContext, text)
    }

    fun deleteQuickNote(id: Long) {
        _quickNotes.value = NexusQuickNotesStore.deleteNote(appContext, id)
    }

    fun clearHistory() {
        activeRequestJob?.cancel()
        geminiHistory.clear()
        val intro = _messages.value.firstOrNull()
        _messages.value = if (intro != null) listOf(intro) else emptyList()
        _orbState.value = LiveOrbState.Idle
        _lastActionBanner.value = null
    }

    fun cancelActiveGeneration() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        if (_orbState.value is LiveOrbState.Thinking || _orbState.value is LiveOrbState.Speaking) {
            _orbState.value = LiveOrbState.Idle
        }
    }

    fun refreshLocalServerStatus(baseUrl: String) {
        viewModelScope.launch {
            _localServerStatus.value = NexusAiClient.fetchStatus(baseUrl)
        }
    }

    fun executeAction(
        action: NexusDeviceAction,
        installedApps: List<InstalledApp>,
        onNavigate: (AppScreen) -> Unit,
        onChangeTheme: (ThemeMode) -> Unit,
        onLockScreen: () -> Unit
    ): ActionExecutionResult {
        val result = NexusActionExecutor.execute(
            context = appContext,
            action = action,
            installedApps = installedApps,
            onNavigate = onNavigate,
            onChangeTheme = onChangeTheme,
            onLockScreen = onLockScreen,
            onNotesUpdated = { _quickNotes.value = it }
        )
        _lastActionBanner.value = result
        return result
    }

    fun sendPrompt(
        rawPrompt: String,
        settings: LauncherSettings,
        installedApps: List<InstalledApp> = emptyList(),
        screenFrame: Bitmap? = null,
        isScreenSharing: Boolean = false,
        onNavigate: (AppScreen) -> Unit = {},
        onChangeTheme: (ThemeMode) -> Unit = {},
        onLockScreen: () -> Unit = {},
        onSpeakReply: ((String) -> Unit)? = null
    ) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank()) return

        activeRequestJob?.cancel()

        val attachedImage: Bitmap?
        val sourceLabel: String?
        when {
            _isCameraActive.value && _latestCameraFrame.value != null -> {
                attachedImage = _latestCameraFrame.value
                sourceLabel = "cámara en vivo"
            }
            isScreenSharing && screenFrame != null -> {
                attachedImage = screenFrame
                sourceLabel = "pantalla compartida"
            }
            else -> {
                attachedImage = null
                sourceLabel = null
            }
        }

        val userBadge = when (sourceLabel) {
            "cámara en vivo" -> "Tú · con cámara"
            "pantalla compartida" -> "Tú · con pantalla"
            else -> "Tú"
        }
        val proposedAction = NexusAiClient.parseLocalAction(prompt)
        _messages.value = _messages.value + AiChatMessage(
            id = System.nanoTime(),
            fromUser = true,
            text = prompt,
            badge = userBadge
        )

        if (_backendMode.value == AiBackendMode.LOCAL_SERVER) {
            activeRequestJob = viewModelScope.launch {
                _orbState.value = LiveOrbState.Thinking(prompt)
                try {
                    val reply = NexusAiClient.sendMessage(settings, prompt, sessionId)
                    val deterministic = NexusActionParser.parseDeterministicAction(prompt)
                    val outcome = deterministic?.let {
                        executeAction(it, installedApps, onNavigate, onChangeTheme, onLockScreen)
                    }
                    _messages.value = _messages.value + reply.copy(
                        deviceAction = deterministic,
                        actionStatus = outcome?.statusMessage
                    )
                    if (settings.aiVoiceRepliesEnabled && onSpeakReply != null) {
                        _orbState.value = LiveOrbState.Speaking(reply.text, reply.badge)
                        onSpeakReply(reply.text)
                    } else {
                        _orbState.value = LiveOrbState.Idle
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local server request failed", e)
                    _orbState.value = LiveOrbState.Error(e.localizedMessage ?: "Error al conectar con NEXUS AI Core.")
                }
            }
            return
        }

        val placeholderId = System.nanoTime() + 1L
        val historySnapshot = if (settings.aiSaveHistory) geminiHistory.toList() else emptyList()
        val deviceSummary = buildDeviceContextSummary(installedApps)

        activeRequestJob = viewModelScope.launch {
            _orbState.value = LiveOrbState.Thinking(prompt)
            var messageInserted = false
            try {
                val result = geminiRepo.streamReply(
                    history = historySnapshot,
                    userPrompt = prompt,
                    deviceContextSummary = deviceSummary,
                    attachedImage = attachedImage,
                    imageSourceLabel = sourceLabel,
                    onPartialText = { partialRaw, modelUsed ->
                        _activeModelName.value = modelUsed
                        val visiblePartial = NexusActionParser.stripActionTagForDisplay(partialRaw)
                        if (visiblePartial.isBlank()) return@streamReply

                        val badge = buildString {
                            append("Gemini · ")
                            append(modelUsed)
                            if (sourceLabel != null) append(" · vista")
                        }
                        if (!messageInserted) {
                            messageInserted = true
                            _messages.value = _messages.value + AiChatMessage(
                                id = placeholderId,
                                fromUser = false,
                                text = visiblePartial,
                                badge = badge,
                                proposedAction = proposedAction
                            )
                        } else {
                            _messages.value = _messages.value.map { msg ->
                                if (msg.id == placeholderId) msg.copy(text = visiblePartial, badge = badge) else msg
                            }
                        }
                        _orbState.value = LiveOrbState.Speaking(visiblePartial, modelUsed)
                    }
                )

                val (cleanFinalText, parsedAiAction) = NexusActionParser.extractActionFromResponse(result.text)
                val resolvedAction = parsedAiAction ?: NexusActionParser.parseDeterministicAction(prompt)
                val actionResult = resolvedAction?.let {
                    executeAction(it, installedApps, onNavigate, onChangeTheme, onLockScreen)
                }

                val finalDisplayText = cleanFinalText.ifBlank {
                    actionResult?.statusMessage ?: ""
                }

                if (finalDisplayText.isBlank()) {
                    _orbState.value = LiveOrbState.Error("Gemini devolvió una respuesta vacía. Intenta de nuevo.")
                    return@launch
                }

                val finalBadge = buildString {
                    append("Gemini · ")
                    append(result.modelUsed)
                    if (sourceLabel != null) append(" · vista")
                }

                if (!messageInserted) {
                    _messages.value = _messages.value + AiChatMessage(
                        id = placeholderId,
                        fromUser = false,
                        text = finalDisplayText,
                        badge = finalBadge,
                        proposedAction = proposedAction,
                        deviceAction = resolvedAction,
                        actionStatus = actionResult?.statusMessage
                    )
                } else {
                    _messages.value = _messages.value.map { msg ->
                        if (msg.id == placeholderId) {
                            msg.copy(
                                text = finalDisplayText,
                                badge = finalBadge,
                                deviceAction = resolvedAction,
                                actionStatus = actionResult?.statusMessage
                            )
                        } else {
                            msg
                        }
                    }
                }

                if (settings.aiSaveHistory) {
                    geminiHistory.add(content("user") { text(prompt) })
                    geminiHistory.add(content("model") { text(finalDisplayText) })
                }

                val spokenOutput = if (actionResult != null && !actionResult.success) {
                    "$finalDisplayText ${actionResult.statusMessage}"
                } else {
                    finalDisplayText
                }

                if (settings.aiVoiceRepliesEnabled && onSpeakReply != null) {
                    _orbState.value = LiveOrbState.Speaking(finalDisplayText, result.modelUsed)
                    onSpeakReply(spokenOutput)
                } else {
                    _orbState.value = LiveOrbState.Idle
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out after fallback", e)
                _orbState.value = LiveOrbState.Error("Se agotó el tiempo de respuesta de Gemini. Reintenta.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini generation failed", e)
                val friendly = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "No se pudo conectar con Gemini."
                _orbState.value = LiveOrbState.Error(friendly)
            }
        }
    }

    private fun buildDeviceContextSummary(installedApps: List<InstalledApp>): String {
        val pm = appContext.packageManager
        val musicApps = buildList {
            if (isPkgInstalled(pm, NexusActionExecutor.PKG_YOUTUBE_MUSIC)) add("YouTube Music")
            if (isPkgInstalled(pm, NexusActionExecutor.PKG_SPOTIFY)) add("Spotify")
            if (isPkgInstalled(pm, NexusActionExecutor.PKG_YOUTUBE)) add("YouTube")
        }
        val appNames = installedApps.take(18).joinToString(", ") { it.label }
        val notesCount = _quickNotes.value.size
        return buildString {
            append("música instalada=")
            append(if (musicApps.isEmpty()) "reproductor del sistema/web" else musicApps.joinToString("+"))
            if (notesCount > 0) {
                append(", notas guardadas=$notesCount")
            }
            if (appNames.isNotBlank()) {
                append(", apps=$appNames")
            }
        }
    }

    private fun isPkgInstalled(pm: PackageManager, pkg: String): Boolean {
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
}
