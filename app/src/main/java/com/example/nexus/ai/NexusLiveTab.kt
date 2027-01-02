package com.example.nexus.ai

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.nexus.core.model.LauncherSettings
import kotlin.math.min

private data class LiveQuickCommand(
    val label: String,
    val prompt: String,
    val icon: ImageVector
)

private val LIVE_QUICK_COMMANDS = listOf(
    LiveQuickCommand("Alarma 7:30", "Pon una alarma a las 7:30 de la mañana", Icons.Rounded.Alarm),
    LiveQuickCommand("Timer 5 min", "Pon un temporizador de 5 minutos", Icons.Rounded.Timer),
    LiveQuickCommand("Música", "Pon música electrónica energética en YouTube Music o Spotify", Icons.Rounded.MusicNote),
    LiveQuickCommand("Calendario", "Agrega un evento mañana a las 10:00 en el calendario llamado Revisión NEXUS", Icons.Rounded.CalendarMonth),
    LiveQuickCommand("Linterna", "Enciende la linterna", Icons.Rounded.FlashlightOn),
    LiveQuickCommand("Ajustes Wi-Fi", "Abre los ajustes de Wi-Fi", Icons.Rounded.Bolt)
)

@Composable
fun NexusLiveTab(
    settings: LauncherSettings,
    orbState: LiveOrbState,
    micRms: Float,
    isCameraActive: Boolean,
    useFrontCamera: Boolean,
    isScreenSharing: Boolean,
    latestScreenFrame: Bitmap?,
    activeModelName: String,
    heyNexusArmed: Boolean,
    lastActionBanner: ActionExecutionResult?,
    onToggleMic: () -> Unit,
    onInterruptSpeaking: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onCameraFrame: (Bitmap) -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleVoiceReplies: () -> Unit,
    onAnalyzeCurrentView: () -> Unit,
    onRunQuickPrompt: (String) -> Unit,
    onDismissActionBanner: () -> Unit,
    onDismissError: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        val isWide = maxWidth >= 680.dp

        if (isWide) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                ) {
                    LiveStatusPills(
                        activeModelName = activeModelName,
                        heyNexusArmed = heyNexusArmed,
                        isCameraActive = isCameraActive,
                        isScreenSharing = isScreenSharing
                    )
                    NexusReactiveOrb(
                        orbState = orbState,
                        micRms = micRms,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    )
                    LiveControlBar(
                        orbState = orbState,
                        voiceRepliesEnabled = settings.aiVoiceRepliesEnabled,
                        isCameraActive = isCameraActive,
                        isScreenSharing = isScreenSharing,
                        onToggleMic = onToggleMic,
                        onInterruptSpeaking = onInterruptSpeaking,
                        onToggleCamera = onToggleCamera,
                        onToggleScreenShare = onToggleScreenShare,
                        onToggleVoiceReplies = onToggleVoiceReplies
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    LiveQuickActionChips(onRunQuickPrompt = onRunQuickPrompt)

                    AnimatedVisibility(visible = lastActionBanner != null) {
                        lastActionBanner?.let { banner ->
                            LiveActionBannerCard(banner = banner, onDismiss = onDismissActionBanner)
                        }
                    }

                    if (isCameraActive || isScreenSharing) {
                        LiveVisionPanel(
                            isCameraActive = isCameraActive,
                            useFrontCamera = useFrontCamera,
                            isScreenSharing = isScreenSharing,
                            latestScreenFrame = latestScreenFrame,
                            onCameraFrame = onCameraFrame,
                            onFlipCamera = onFlipCamera,
                            onAnalyzeCurrentView = onAnalyzeCurrentView,
                            onStopScreenShare = onToggleScreenShare,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1.1f)
                        )
                    }

                    LiveTranscriptCard(
                        orbState = orbState,
                        onDismissError = onDismissError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize()
            ) {
                LiveStatusPills(
                    activeModelName = activeModelName,
                    heyNexusArmed = heyNexusArmed,
                    isCameraActive = isCameraActive,
                    isScreenSharing = isScreenSharing
                )

                Spacer(modifier = Modifier.height(6.dp))
                LiveQuickActionChips(onRunQuickPrompt = onRunQuickPrompt)

                AnimatedVisibility(visible = lastActionBanner != null) {
                    lastActionBanner?.let { banner ->
                        LiveActionBannerCard(
                            banner = banner,
                            onDismiss = onDismissActionBanner,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }

                if (isCameraActive || isScreenSharing) {
                    LiveVisionPanel(
                        isCameraActive = isCameraActive,
                        useFrontCamera = useFrontCamera,
                        isScreenSharing = isScreenSharing,
                        latestScreenFrame = latestScreenFrame,
                        onCameraFrame = onCameraFrame,
                        onFlipCamera = onFlipCamera,
                        onAnalyzeCurrentView = onAnalyzeCurrentView,
                        onStopScreenShare = onToggleScreenShare,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(195.dp)
                            .padding(top = 6.dp)
                    )
                } else {
                    NexusReactiveOrb(
                        orbState = orbState,
                        micRms = micRms,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    )
                }

                LiveTranscriptCard(
                    orbState = orbState,
                    onDismissError = onDismissError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCameraActive || isScreenSharing) 130.dp else 120.dp)
                        .padding(vertical = 6.dp)
                )

                LiveControlBar(
                    orbState = orbState,
                    voiceRepliesEnabled = settings.aiVoiceRepliesEnabled,
                    isCameraActive = isCameraActive,
                    isScreenSharing = isScreenSharing,
                    onToggleMic = onToggleMic,
                    onInterruptSpeaking = onInterruptSpeaking,
                    onToggleCamera = onToggleCamera,
                    onToggleScreenShare = onToggleScreenShare,
                    onToggleVoiceReplies = onToggleVoiceReplies
                )
            }
        }
    }
}

@Composable
private fun LiveQuickActionChips(onRunQuickPrompt: (String) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(LIVE_QUICK_COMMANDS) { cmd ->
            AssistChip(
                onClick = { onRunQuickPrompt(cmd.prompt) },
                label = { Text(cmd.label, maxLines = 1) },
                leadingIcon = {
                    Icon(
                        imageVector = cmd.icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun LiveActionBannerCard(
    banner: ActionExecutionResult,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (banner.success) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
        border = BorderStroke(
            1.dp,
            if (banner.success) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (banner.success) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = banner.statusMessage,
                style = MaterialTheme.typography.labelMedium,
                color = if (banner.success) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar aviso", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun LiveStatusPills(
    activeModelName: String,
    heyNexusArmed: Boolean,
    isCameraActive: Boolean,
    isScreenSharing: Boolean
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = activeModelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (heyNexusArmed) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = "\"Hey Nexus\" activo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        if (isCameraActive || isScreenSharing) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
            ) {
                Text(
                    text = if (isCameraActive) "Cámara en vivo" else "Pantalla compartida",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun NexusReactiveOrb(
    orbState: LiveOrbState,
    micRms: Float,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error

    val infinite = rememberInfiniteTransition(label = "nexus_orb_transition")
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing)
        ),
        label = "orb_rotation"
    )
    val smoothRms by animateFloatAsState(
        targetValue = micRms,
        animationSpec = tween(durationMillis = 110),
        label = "orb_rms"
    )

    val (coreColor, accentColor, stateLabel) = when (orbState) {
        is LiveOrbState.Idle -> Triple(primary, secondary, "Toca el micrófono o di \"Hey Nexus\"")
        is LiveOrbState.Listening -> Triple(primary, tertiary, "Escuchando tu voz…")
        is LiveOrbState.Thinking -> Triple(tertiary, primary, "Pensando con Gemini…")
        is LiveOrbState.Speaking -> Triple(secondary, primary, "Hablando · toca para interrumpir")
        is LiveOrbState.Error -> Triple(errorColor, primary, "Revisa el mensaje y vuelve a intentar")
    }

    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = min(size.width, size.height) * 0.27f
            val rmsBoost = if (orbState is LiveOrbState.Listening) smoothRms * baseRadius * 0.38f else 0f
            val animatedRadius = when (orbState) {
                is LiveOrbState.Idle -> baseRadius * (0.94f + (pulse - 0.92f) * 0.5f)
                is LiveOrbState.Listening -> baseRadius + rmsBoost
                is LiveOrbState.Thinking -> baseRadius * pulse
                is LiveOrbState.Speaking -> baseRadius * (0.96f + (pulse - 0.92f) * 1.15f)
                is LiveOrbState.Error -> baseRadius * 0.9f
            }
            val center = Offset(size.width / 2f, size.height / 2f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreColor.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = animatedRadius * 2.15f
                ),
                radius = animatedRadius * 2.15f,
                center = center
            )

            rotate(degrees = if (orbState is LiveOrbState.Thinking) rotation * 2.4f else rotation, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            coreColor.copy(alpha = 0.7f),
                            accentColor.copy(alpha = 0.85f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    radius = animatedRadius * 1.32f,
                    center = center,
                    style = Stroke(width = 4.dp.toPx())
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.92f), coreColor, accentColor.copy(alpha = 0.75f)),
                    center = Offset(center.x - animatedRadius * 0.22f, center.y - animatedRadius * 0.24f),
                    radius = animatedRadius * 1.25f
                ),
                radius = animatedRadius,
                center = center
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
        ) {
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LiveVisionPanel(
    isCameraActive: Boolean,
    useFrontCamera: Boolean,
    isScreenSharing: Boolean,
    latestScreenFrame: Bitmap?,
    onCameraFrame: (Bitmap) -> Unit,
    onFlipCamera: () -> Unit,
    onAnalyzeCurrentView: () -> Unit,
    onStopScreenShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        if (isCameraActive) {
            NexusCameraPreview(
                useFrontCamera = useFrontCamera,
                onFrameCaptured = onCameraFrame,
                onFlipCamera = onFlipCamera,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else if (isScreenSharing) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (latestScreenFrame != null) {
                        Image(
                            bitmap = latestScreenFrame.asImageBitmap(),
                            contentDescription = "Vista previa de pantalla compartida",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(22.dp))
                        )
                    } else {
                        Text(
                            text = "Capturando pantalla… puedes cambiar de app y hablarle a NEXUS.AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Pantalla compartida activa",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onAnalyzeCurrentView,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_analyze_frame_button")
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isCameraActive) "¿Qué ves?" else "Analizar pantalla")
            }
            if (isScreenSharing) {
                OutlinedButton(
                    onClick = onStopScreenShare,
                    modifier = Modifier.testTag("ai_stop_screen_share_button")
                ) {
                    Text("Detener")
                }
            }
        }
    }
}

@Composable
private fun LiveTranscriptCard(
    orbState: LiveOrbState,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isError = orbState is LiveOrbState.Error
    val (title, body) = when (orbState) {
        is LiveOrbState.Idle -> "NEXUS.AI Live" to "Pídeme alarmas, temporizadores, música en YouTube Music o Spotify, eventos en tu calendario, notas o análisis con cámara y pantalla."
        is LiveOrbState.Listening -> "Escuchando" to orbState.partialTranscript.ifBlank { "Habla ahora…" }
        is LiveOrbState.Thinking -> "Tu consulta" to orbState.userPrompt
        is LiveOrbState.Speaking -> "Gemini · ${orbState.model}" to orbState.text
        is LiveOrbState.Error -> "Error real del servicio" to orbState.message
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isError) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                if (isError) {
                    FilledTonalIconButton(
                        onClick = onDismissError,
                        modifier = Modifier.testTag("ai_dismiss_error_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar error", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}

@Composable
private fun LiveControlBar(
    orbState: LiveOrbState,
    voiceRepliesEnabled: Boolean,
    isCameraActive: Boolean,
    isScreenSharing: Boolean,
    onToggleMic: () -> Unit,
    onInterruptSpeaking: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleVoiceReplies: () -> Unit
) {
    val isListening = orbState is LiveOrbState.Listening
    val isSpeaking = orbState is LiveOrbState.Speaking

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            FilledIconToggleButton(
                checked = isCameraActive,
                onCheckedChange = { onToggleCamera() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_camera_toggle_button")
            ) {
                Icon(
                    imageVector = if (isCameraActive) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    contentDescription = stringResource(R.string.cd_ai_camera_toggle)
                )
            }

            FilledIconToggleButton(
                checked = isScreenSharing,
                onCheckedChange = { onToggleScreenShare() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_screen_share_toggle_button")
            ) {
                Icon(
                    imageVector = if (isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                    contentDescription = stringResource(R.string.cd_ai_screen_share_toggle)
                )
            }

            Surface(
                shape = CircleShape,
                color = when {
                    isListening -> MaterialTheme.colorScheme.error
                    isSpeaking -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.primary
                },
                onClick = { if (isSpeaking) onInterruptSpeaking() else onToggleMic() },
                modifier = Modifier
                    .size(62.dp)
                    .testTag("ai_live_mic_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (isListening || isSpeaking) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.cd_ai_mic_toggle),
                        tint = if (isListening) MaterialTheme.colorScheme.onError
                        else if (isSpeaking) MaterialTheme.colorScheme.onSecondary
                        else MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            FilledIconToggleButton(
                checked = voiceRepliesEnabled,
                onCheckedChange = { onToggleVoiceReplies() },
                colors = IconButtonDefaults.filledIconToggleButtonColors(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_voice_mute_button")
            ) {
                Icon(
                    imageVector = if (voiceRepliesEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = stringResource(R.string.cd_ai_voice_mute)
                )
            }
        }
    }
}
