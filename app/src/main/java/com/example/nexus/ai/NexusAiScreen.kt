package com.example.nexus.ai

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.InstalledApp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.ThemeMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusAiScreen(
    settings: LauncherSettings,
    installedApps: List<InstalledApp> = emptyList(),
    autoStartLive: Boolean = false,
    initialVoicePrompt: String = "",
    onConsumeAutoStart: () -> Unit = {},
    onBack: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onLockScreen: () -> Unit = {},
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    liveViewModel: NexusLiveViewModel = viewModel()
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var pendingAction by remember { mutableStateOf<AiProposedAction?>(null) }

    val backendMode by liveViewModel.backendMode.collectAsStateWithLifecycle()
    val orbState by liveViewModel.orbState.collectAsStateWithLifecycle()
    val messages by liveViewModel.messages.collectAsStateWithLifecycle()
    val activeModelName by liveViewModel.activeModelName.collectAsStateWithLifecycle()
    val micRms by liveViewModel.micRms.collectAsStateWithLifecycle()
    val isCameraActive by liveViewModel.isCameraActive.collectAsStateWithLifecycle()
    val useFrontCamera by liveViewModel.useFrontCamera.collectAsStateWithLifecycle()
    val localServerStatus by liveViewModel.localServerStatus.collectAsStateWithLifecycle()
    val quickNotes by liveViewModel.quickNotes.collectAsStateWithLifecycle()
    val lastActionBanner by liveViewModel.lastActionBanner.collectAsStateWithLifecycle()
    val isScreenSharing by ScreenCaptureHub.isSharing.collectAsStateWithLifecycle()
    val latestScreenFrame by ScreenCaptureHub.latestFrame.collectAsStateWithLifecycle()

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val latestSettings = rememberUpdatedSettings(settings)
    val latestApps = androidx.compose.runtime.rememberUpdatedState(installedApps)
    var shouldResumeListeningAfterTts by remember { mutableStateOf(false) }

    val managedVoice = remember(context) {
        NexusVoiceController(
            context = context,
            onRmsChanged = { rms -> liveViewModel.setMicRms(rms) },
            onPartialResult = { text -> liveViewModel.setPartialTranscript(text) },
            onFinalResult = { raw ->
                val cleaned = if (containsWakeWord(raw)) stripWakeWord(raw) else raw
                if (cleaned.isBlank()) {
                    liveViewModel.setListening(false)
                    return@NexusVoiceController
                }
                shouldResumeListeningAfterTts = latestSettings.value.aiContinuousMode &&
                    latestSettings.value.aiVoiceRepliesEnabled &&
                    hasAudioPermission
                liveViewModel.sendPrompt(
                    rawPrompt = cleaned,
                    settings = latestSettings.value,
                    installedApps = latestApps.value,
                    screenFrame = ScreenCaptureHub.latestFrame.value,
                    isScreenSharing = ScreenCaptureHub.isSharing.value,
                    onNavigate = onNavigate,
                    onChangeTheme = onChangeTheme,
                    onLockScreen = onLockScreen,
                    onSpeakReply = { reply ->
                        if (latestSettings.value.aiVoiceRepliesEnabled) {
                            voiceRefSpeak(reply)
                        }
                    }
                )
            },
            onListeningStateChanged = { listening -> liveViewModel.setListening(listening) },
            onSpeakingStateChanged = { speaking -> liveViewModel.setSpeaking(speaking) },
            onSpeechDone = {
                liveViewModel.setSpeaking(false)
                if (shouldResumeListeningAfterTts && selectedTab == 0 && latestSettings.value.aiContinuousMode) {
                    shouldResumeListeningAfterTts = false
                    startSafeSingleTurn()
                }
            },
            onError = { err ->
                shouldResumeListeningAfterTts = false
                liveViewModel.setError(err)
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            managedVoice.destroy()
            liveViewModel.toggleCamera(false)
        }
    }

    LaunchedEffect(managedVoice) {
        ActiveVoiceBridge.controller = managedVoice
    }
    DisposableEffect(managedVoice) {
        onDispose {
            if (ActiveVoiceBridge.controller === managedVoice) {
                ActiveVoiceBridge.controller = null
            }
        }
    }

    LaunchedEffect(settings.aiVoiceRate) {
        managedVoice.setSpeechRate(settings.aiVoiceRate)
    }

    LaunchedEffect(settings.nexusAiBaseUrl) {
        liveViewModel.refreshLocalServerStatus(settings.nexusAiBaseUrl)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            managedVoice.startSingleTurnListening()
        } else {
            liveViewModel.setError("Permiso de micrófono denegado. Actívalo para hablar con NEXUS.AI Live.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            liveViewModel.toggleCamera(true)
        } else {
            liveViewModel.setError("Permiso de cámara denegado. Actívalo para compartir la cámara con Gemini.")
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenCaptureHub.start(context, result.resultCode, result.data!!)
        } else {
            liveViewModel.setError("Se canceló la solicitud para compartir pantalla.")
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
    }

    val toggleMicAction: () -> Unit = {
        liveViewModel.clearError()
        if (orbState is LiveOrbState.Listening) {
            shouldResumeListeningAfterTts = false
            managedVoice.stopListening()
        } else if (hasAudioPermission) {
            managedVoice.startSingleTurnListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val toggleCameraAction: () -> Unit = {
        liveViewModel.clearError()
        if (isCameraActive) {
            liveViewModel.toggleCamera(false)
        } else if (hasCameraPermission) {
            liveViewModel.toggleCamera(true)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val toggleScreenShareAction: () -> Unit = {
        liveViewModel.clearError()
        if (isScreenSharing) {
            ScreenCaptureHub.stop(context)
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
            }
        }
    }

    LaunchedEffect(autoStartLive, initialVoicePrompt) {
        if (autoStartLive) {
            selectedTab = 0
            onConsumeAutoStart()
            if (initialVoicePrompt.isNotBlank()) {
                liveViewModel.sendPrompt(
                    rawPrompt = initialVoicePrompt,
                    settings = settings,
                    installedApps = installedApps,
                    screenFrame = ScreenCaptureHub.latestFrame.value,
                    isScreenSharing = ScreenCaptureHub.isSharing.value,
                    onNavigate = onNavigate,
                    onChangeTheme = onChangeTheme,
                    onLockScreen = onLockScreen,
                    onSpeakReply = { reply ->
                        if (settings.aiVoiceRepliesEnabled) {
                            managedVoice.speak(reply)
                        }
                    }
                )
            } else if (hasAudioPermission) {
                managedVoice.startSingleTurnListening()
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("NEXUS.AI Live")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ai_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (messages.size > 1) {
                        IconButton(
                            onClick = {
                                shouldResumeListeningAfterTts = false
                                managedVoice.stopSpeaking()
                                liveViewModel.clearHistory()
                            },
                            modifier = Modifier.testTag("ai_clear_history")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Limpiar historial")
                        }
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
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 980.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Live") },
                        modifier = Modifier.testTag("ai_tab_live")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            shouldResumeListeningAfterTts = false
                            managedVoice.stopListening()
                            selectedTab = 1
                        },
                        text = { Text("Chat") },
                        modifier = Modifier.testTag("ai_tab_chat")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Notas y Acciones") },
                        modifier = Modifier.testTag("ai_tab_guide")
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text("Ajustes IA") },
                        modifier = Modifier.testTag("ai_tab_config")
                    )
                }

                when (selectedTab) {
                    0 -> NexusLiveTab(
                        settings = settings,
                        orbState = orbState,
                        micRms = micRms,
                        isCameraActive = isCameraActive,
                        useFrontCamera = useFrontCamera,
                        isScreenSharing = isScreenSharing,
                        latestScreenFrame = latestScreenFrame,
                        activeModelName = activeModelName,
                        heyNexusArmed = settings.heyNexusEnabled && hasAudioPermission,
                        lastActionBanner = lastActionBanner,
                        onToggleMic = toggleMicAction,
                        onInterruptSpeaking = {
                            shouldResumeListeningAfterTts = false
                            managedVoice.stopSpeaking()
                            liveViewModel.cancelActiveGeneration()
                        },
                        onToggleCamera = toggleCameraAction,
                        onFlipCamera = liveViewModel::flipCamera,
                        onCameraFrame = liveViewModel::updateCameraFrame,
                        onToggleScreenShare = toggleScreenShareAction,
                        onToggleVoiceReplies = {
                            val next = !settings.aiVoiceRepliesEnabled
                            if (!next) {
                                shouldResumeListeningAfterTts = false
                                managedVoice.stopSpeaking()
                            }
                            onUpdateSettings { it.copy(aiVoiceRepliesEnabled = next) }
                        },
                        onAnalyzeCurrentView = {
                            val prompt = if (isCameraActive) {
                                "Describe brevemente qué ves en mi cámara y cómo puedes ayudarme."
                            } else {
                                "Describe qué aparece en mi pantalla compartida y dame ayuda útil."
                            }
                            liveViewModel.sendPrompt(
                                rawPrompt = prompt,
                                settings = settings,
                                installedApps = installedApps,
                                screenFrame = latestScreenFrame,
                                isScreenSharing = isScreenSharing,
                                onNavigate = onNavigate,
                                onChangeTheme = onChangeTheme,
                                onLockScreen = onLockScreen,
                                onSpeakReply = { reply ->
                                    if (settings.aiVoiceRepliesEnabled) {
                                        managedVoice.speak(reply)
                                    }
                                }
                            )
                        },
                        onRunQuickPrompt = { quickPrompt ->
                            liveViewModel.sendPrompt(
                                rawPrompt = quickPrompt,
                                settings = settings,
                                installedApps = installedApps,
                                screenFrame = latestScreenFrame,
                                isScreenSharing = isScreenSharing,
                                onNavigate = onNavigate,
                                onChangeTheme = onChangeTheme,
                                onLockScreen = onLockScreen,
                                onSpeakReply = { reply ->
                                    if (settings.aiVoiceRepliesEnabled) {
                                        managedVoice.speak(reply)
                                    }
                                }
                            )
                        },
                        onDismissActionBanner = liveViewModel::dismissActionBanner,
                        onDismissError = liveViewModel::clearError
                    )

                    1 -> AiChatTab(
                        backendMode = backendMode,
                        activeModelName = activeModelName,
                        orbState = orbState,
                        messages = messages,
                        onSend = { prompt ->
                            liveViewModel.sendPrompt(
                                rawPrompt = prompt,
                                settings = settings,
                                installedApps = installedApps,
                                screenFrame = latestScreenFrame,
                                isScreenSharing = isScreenSharing,
                                onNavigate = onNavigate,
                                onChangeTheme = onChangeTheme,
                                onLockScreen = onLockScreen,
                                onSpeakReply = null
                            )
                        },
                        onSelectAction = { pendingAction = it },
                        onReplayDeviceAction = { devAction ->
                            liveViewModel.executeAction(
                                action = devAction,
                                installedApps = installedApps,
                                onNavigate = onNavigate,
                                onChangeTheme = onChangeTheme,
                                onLockScreen = onLockScreen
                            )
                        }
                    )

                    2 -> AiActionsAndNotesTab(
                        quickNotes = quickNotes,
                        onAddNote = liveViewModel::addQuickNote,
                        onDeleteNote = liveViewModel::deleteQuickNote,
                        onTestPrompt = { sample ->
                            selectedTab = 1
                            liveViewModel.sendPrompt(
                                rawPrompt = sample,
                                settings = settings,
                                installedApps = installedApps,
                                screenFrame = latestScreenFrame,
                                isScreenSharing = isScreenSharing,
                                onNavigate = onNavigate,
                                onChangeTheme = onChangeTheme,
                                onLockScreen = onLockScreen,
                                onSpeakReply = null
                            )
                        },
                        onRequestAction = { pendingAction = it }
                    )

                    3 -> AiProviderTab(
                        settings = settings,
                        backendMode = backendMode,
                        status = localServerStatus,
                        hasAudioPermission = hasAudioPermission,
                        onSelectBackend = liveViewModel::setBackendMode,
                        onRequestAudioPermission = {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onUpdateSettings = onUpdateSettings,
                        onRecheckLocal = {
                            liveViewModel.refreshLocalServerStatus(settings.nexusAiBaseUrl)
                        }
                    )
                }
            }
        }
    }

    pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            icon = { Icon(Icons.Rounded.Shield, contentDescription = null) },
            title = { Text("Confirmar acción") },
            text = { Text("${action.label}\n\n${action.description}") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingAction = null
                        action.themeMode?.let(onChangeTheme)
                        action.targetScreen?.let(onNavigate)
                    },
                    modifier = Modifier.testTag("ai_confirm_action")
                ) {
                    Text("Ejecutar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) { Text("Cancelar") }
            }
        )
    }
}

private object ActiveVoiceBridge {
    var controller: NexusVoiceController? = null
}

private fun voiceRefSpeak(text: String) {
    ActiveVoiceBridge.controller?.speak(text)
}

private fun startSafeSingleTurn() {
    ActiveVoiceBridge.controller?.startSingleTurnListening()
}

@Composable
private fun rememberUpdatedSettings(settings: LauncherSettings): androidx.compose.runtime.State<LauncherSettings> =
    androidx.compose.runtime.rememberUpdatedState(settings)

@Composable
private fun AiChatTab(
    backendMode: AiBackendMode,
    activeModelName: String,
    orbState: LiveOrbState,
    messages: List<AiChatMessage>,
    onSend: (String) -> Unit,
    onSelectAction: (AiProposedAction) -> Unit,
    onReplayDeviceAction: (NexusDeviceAction) -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isBusy = orbState is LiveOrbState.Thinking

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (backendMode == AiBackendMode.GEMINI_FIREBASE) {
                        "Gemini real ($activeModelName) con acciones en Reloj, Música (YT Music / Spotify), Calendario, Apps y Notas."
                    } else {
                        "Usando servidor opcional NEXUS AI Core local."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
                listOf(
                    "Pon una alarma a las 7:30",
                    "Temporizador de 5 minutos",
                    "Pon música en Spotify",
                    "Pon música en YouTube Music",
                    "Agrega cita mañana en el calendario"
                )
            ) { quick ->
                FilterChip(
                    selected = false,
                    onClick = { onSend(quick) },
                    label = { Text(quick) }
                )
            }
        }

        if (orbState is LiveOrbState.Error) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = orbState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(messages, key = { it.id }) { msg ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (msg.fromUser) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = msg.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(text = msg.text, style = MaterialTheme.typography.bodyMedium)

                        msg.deviceAction?.let { devAct ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = devAct.summaryLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        msg.actionStatus?.let { st ->
                                            Text(
                                                text = st,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    TextButton(onClick = { onReplayDeviceAction(devAct) }) {
                                        Text("Repetir")
                                    }
                                }
                            }
                        }

                        msg.proposedAction?.let { act ->
                            OutlinedButton(onClick = { onSelectAction(act) }) {
                                Text(act.label)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ej. Pon alarma a las 7, pon música en Spotify…") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_chat_input")
            )
            Button(
                enabled = input.isNotBlank() && !isBusy,
                onClick = {
                    val prompt = input.trim()
                    input = ""
                    onSend(prompt)
                },
                modifier = Modifier.testTag("ai_send_button")
            ) {
                if (isBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar")
            }
        }
    }
}

private data class AiCapabilityShowcase(
    val title: String,
    val description: String,
    val examplePrompt: String
)

private val AI_CAPABILITIES = listOf(
    AiCapabilityShowcase(
        "Despertador y Alarmas",
        "Crea alarmas con hora exacta y etiqueta directamente en tu app de Reloj.",
        "Pon una alarma a las 7:15 llamada Trabajo"
    ),
    AiCapabilityShowcase(
        "Temporizador / Cuenta regresiva",
        "Inicia temporizadores en segundos o minutos al instante.",
        "Pon un temporizador de 10 minutos para pasta"
    ),
    AiCapabilityShowcase(
        "Música en YouTube Music y Spotify",
        "Detecta si tienes YouTube Music o Spotify instalado y abre la canción o artista que pidas.",
        "Pon música de Daft Punk en Spotify"
    ),
    AiCapabilityShowcase(
        "Agenda y Calendario",
        "Calcula fechas como hoy, mañana o próximo viernes y prepara el evento en tu Calendario.",
        "Agrega un evento mañana a las 15:00 llamado Entrega del proyecto"
    ),
    AiCapabilityShowcase(
        "Abrir cualquier app y Ajustes rápidos",
        "Abre aplicaciones instaladas por nombre, ajustes de Wi-Fi, Bluetooth, brillo o sonido.",
        "Abre los ajustes de Bluetooth"
    ),
    AiCapabilityShowcase(
        "Linterna, Búsquedas y Bloqueo NEXUS",
        "Controla el flash/linterna, busca en web o YouTube, o bloquea con NEXUS Lock.",
        "Enciende la linterna"
    )
)

@Composable
private fun AiActionsAndNotesTab(
    quickNotes: List<QuickNoteItem>,
    onAddNote: (String) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onTestPrompt: (String) -> Unit,
    onRequestAction: (AiProposedAction) -> Unit
) {
    var noteDraft by remember { mutableStateOf("") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NoteAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Notas rápidas de NEXUS.AI (${quickNotes.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            placeholder = { Text("Ej. Comprar cargador USB-C…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("ai_quick_note_input")
                        )
                        Button(
                            enabled = noteDraft.isNotBlank(),
                            onClick = {
                                onAddNote(noteDraft)
                                noteDraft = ""
                            },
                            modifier = Modifier.testTag("ai_add_note_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Añadir nota")
                        }
                    }
                    if (quickNotes.isEmpty()) {
                        Text(
                            text = "También puedes decirle a NEXUS: \"Anota comprar pan\" o \"Guarda una nota\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        quickNotes.forEach { note ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp)
                                ) {
                                    Text(
                                        text = note.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onDeleteNote(note.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar nota")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Superpoderes de NEXUS.AI Live (toca Probar o pídelo por voz)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        items(AI_CAPABILITIES) { cap ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cap.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            cap.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AssistChip(
                        onClick = { onTestPrompt(cap.examplePrompt) },
                        label = { Text("Probar") },
                        leadingIcon = {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }

        item {
            Text(
                "Ajustes rápidos del launcher",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        items(NexusAiClient.settingsCatalog) { entry ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${entry.category} · ${entry.name}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            entry.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            onRequestAction(
                                AiProposedAction(
                                    label = "Abrir NEXUS Settings",
                                    description = "Ir a la categoría ${entry.category}.",
                                    targetScreen = AppScreen.SETTINGS
                                )
                            )
                        }
                    ) { Text("Ir") }
                }
            }
        }
    }
}

@Composable
private fun AiProviderTab(
    settings: LauncherSettings,
    backendMode: AiBackendMode,
    status: AiServerStatus,
    hasAudioPermission: Boolean,
    onSelectBackend: (AiBackendMode) -> Unit,
    onRequestAudioPermission: () -> Unit,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onRecheckLocal: () -> Unit
) {
    var draftUrl by remember(settings.nexusAiBaseUrl) { mutableStateOf(settings.nexusAiBaseUrl) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                Text("Motor de IA", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiBackendMode.entries.forEach { mode ->
                        FilterChip(
                            selected = backendMode == mode,
                            onClick = { onSelectBackend(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Text(
                    "Gemini Real usa Firebase AI Logic (gemini-4-hydrogen con respaldo automático a gemini-3.5-flash-lite). No requiere API key y mantiene activos los filtros de seguridad estándar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Voz y activación \"Hey Nexus\"", style = MaterialTheme.typography.titleMedium)
                }

                AiToggleRow(
                    title = "Activar \"Hey Nexus\" en el inicio",
                    subtitle = "Escucha localmente mientras usas el launcher para abrir NEXUS.AI Live por voz.",
                    checked = settings.heyNexusEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !hasAudioPermission) {
                            onRequestAudioPermission()
                        }
                        onUpdateSettings { it.copy(heyNexusEnabled = enabled) }
                    }
                )

                AiToggleRow(
                    title = "Respuestas habladas (voz)",
                    subtitle = "Lee en voz alta las respuestas de NEXUS.AI Live en español.",
                    checked = settings.aiVoiceRepliesEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(aiVoiceRepliesEnabled = v) } }
                )

                AiToggleRow(
                    title = "Conversación continua",
                    subtitle = "Vuelve a escuchar automáticamente después de que NEXUS termina de hablar.",
                    checked = settings.aiContinuousMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(aiContinuousMode = v) } }
                )

                Column {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Velocidad de voz", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${String.format(Locale.US, "%.2f", settings.aiVoiceRate)}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.aiVoiceRate,
                        onValueChange = { v -> onUpdateSettings { it.copy(aiVoiceRate = v) } },
                        valueRange = 0.75f..1.45f
                    )
                }

                AiToggleRow(
                    title = "Recordar contexto de conversación",
                    subtitle = "Mantiene el historial de mensajes durante esta sesión.",
                    checked = settings.aiSaveHistory,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(aiSaveHistory = v) } }
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                Text("Servidor local opcional (NEXUS AI Core)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Estado: ${status.provider} · ${status.notice}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draftUrl,
                    onValueChange = { draftUrl = it },
                    label = { Text("URL de NEXUS AI Core") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onUpdateSettings { it.copy(nexusAiBaseUrl = draftUrl.trim()) } }) {
                        Text("Guardar URL")
                    }
                    OutlinedButton(onClick = onRecheckLocal) {
                        Text("Probar conexión")
                    }
                }
            }
        }
    }
}

@Composable
private fun AiToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
