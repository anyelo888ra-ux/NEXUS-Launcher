package com.example.nexus.ai

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.ThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusAiScreen(
    settings: LauncherSettings,
    onBack: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var serverStatus by remember {
        mutableStateOf(
            AiServerStatus(
                online = false,
                provider = "local",
                model = "nexus-local-rules-v2",
                isGenerativeAi = false,
                notice = "Comprobando conexión con NEXUS AI Core…"
            )
        )
    }
    var pendingAction by remember { mutableStateOf<AiProposedAction?>(null) }
    val sessionId = remember { "android_${System.currentTimeMillis()}" }
    val messages = remember {
        mutableStateListOf(
            AiChatMessage(
                id = 1L,
                fromUser = false,
                text = "Bienvenido a NEXUS AI. Mientras no conectes un proveedor en el servidor NEXUS AI Core, las respuestas provienen del asistente local por reglas (no existe ningún modelo propio entrenado ni claves guardadas en esta app).",
                badge = "Estado transparente"
            )
        )
    }

    LaunchedEffect(settings.nexusAiBaseUrl) {
        serverStatus = NexusAiClient.fetchStatus(settings.nexusAiBaseUrl)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NEXUS AI") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ai_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (messages.size > 1) {
                        IconButton(
                            onClick = {
                                val intro = messages.first()
                                messages.clear()
                                messages.add(intro)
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
                    .widthIn(max = 820.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Asistente") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Guía del sistema") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Proveedor") })
                }

                when (selectedTab) {
                    0 -> AiChatTab(
                        status = serverStatus,
                        messages = messages,
                        onSend = { prompt ->
                            messages.add(
                                AiChatMessage(
                                    id = System.nanoTime(),
                                    fromUser = true,
                                    text = prompt,
                                    badge = "Tú"
                                )
                            )
                            scope.launch {
                                val reply = NexusAiClient.sendMessage(settings, prompt, sessionId)
                                messages.add(reply)
                            }
                        },
                        onSelectAction = { pendingAction = it }
                    )

                    1 -> AiSystemGuideTab(onRequestAction = { pendingAction = it })

                    2 -> AiProviderTab(
                        settings = settings,
                        status = serverStatus,
                        onSaveUrl = { url -> onUpdateSettings { it.copy(nexusAiBaseUrl = url.trim()) } },
                        onToggleHistory = { enabled -> onUpdateSettings { it.copy(aiSaveHistory = enabled) } },
                        onRecheck = {
                            scope.launch { serverStatus = NexusAiClient.fetchStatus(settings.nexusAiBaseUrl) }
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

@Composable
private fun AiChatTab(
    status: AiServerStatus,
    messages: List<AiChatMessage>,
    onSend: (String) -> Unit,
    onSelectAction: (AiProposedAction) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (status.isGenerativeAi) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                Icon(
                    imageVector = if (status.isGenerativeAi) Icons.Rounded.AutoAwesome else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(status.notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("¿Cómo actualizo?", "Activar modo claro", "Copia JSON").forEach { quick ->
                FilterChip(
                    selected = false,
                    onClick = { onSend(quick) },
                    label = { Text(quick) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(messages, key = { it.id }) { msg ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (msg.fromUser) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(14.dp)) {
                        Text(msg.badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium)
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Pregunta o comando (ej. abrir ajustes)…") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f).testTag("ai_chat_input")
            )
            Button(
                enabled = input.isNotBlank() && !sending,
                onClick = {
                    val prompt = input.trim()
                    input = ""
                    sending = true
                    onSend(prompt)
                    sending = false
                },
                modifier = Modifier.testTag("ai_send_button")
            ) {
                if (sending) CircularProgressIndicator(modifier = Modifier.size(18.dp))
                else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar")
            }
        }
    }
}

@Composable
private fun AiSystemGuideTab(onRequestAction: (AiProposedAction) -> Unit) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        item {
            Text(
                "Ayuda contextual y acciones permitidas (siempre requieren confirmación explícita).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(NexusAiClient.settingsCatalog) { entry ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${entry.category} · ${entry.name}", style = MaterialTheme.typography.titleSmall)
                        Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    status: AiServerStatus,
    onSaveUrl: (String) -> Unit,
    onToggleHistory: (Boolean) -> Unit,
    onRecheck: () -> Unit
) {
    var draftUrl by remember(settings.nexusAiBaseUrl) { mutableStateOf(settings.nexusAiBaseUrl) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                Text("Arquitectura segura sin claves en el cliente", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Las API keys nunca se guardan en Android ni en GitHub Pages. Conecta este cliente a tu instancia del servidor NEXUS AI Core.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Estado: ${status.provider} (${status.model})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        OutlinedTextField(
            value = draftUrl,
            onValueChange = { draftUrl = it },
            label = { Text("URL de NEXUS AI Core") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSaveUrl(draftUrl) }) { Text("Guardar URL") }
            OutlinedButton(onClick = onRecheck) { Text("Probar conexión") }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Guardar historial opcional en sesión", style = MaterialTheme.typography.titleSmall)
                Text("Desactívalo para consultas sin memoria.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = settings.aiSaveHistory, onCheckedChange = onToggleHistory)
        }
    }
}
