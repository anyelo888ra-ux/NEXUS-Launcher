package com.example.nexus.updater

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.nexus.core.model.UpdateChannel
import com.example.nexus.core.model.UpdateCheckState
import com.example.nexus.core.model.UpdateReleaseInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateCenterScreen(
    updateState: UpdateCheckState,
    lastCheckEpochMs: Long,
    currentChannel: UpdateChannel = UpdateChannel.STABLE,
    onChangeChannel: (UpdateChannel) -> Unit = {},
    onBack: () -> Unit,
    onCheckNow: () -> Unit,
    onDownload: (UpdateReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit = {},
    onInstallApk: (String) -> Unit,
    onPostpone: (String) -> Unit,
    onOpenGitHub: (String) -> Unit
) {
    BackHandler { onBack() }

    val lastCheckedLabel = if (lastCheckEpochMs > 0L) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(lastCheckEpochMs))
    } else "Nunca"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NEXUS Update Center") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("updater_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onCheckNow,
                        enabled = updateState !is UpdateCheckState.Checking && updateState !is UpdateCheckState.Downloading
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Buscar actualizaciones")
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(16.dp)
            ) {
                // Installed version summary
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("NEXUS Launcher", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Versión instalada: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Última comprobación: $lastCheckedLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Channel selector (Stable / Beta / Development)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    UpdateChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = currentChannel == ch,
                            onClick = { onChangeChannel(ch) },
                            label = { Text(ch.label) }
                        )
                    }
                }

                // Dynamic release state card
                when (updateState) {
                    UpdateCheckState.Idle -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text("Canal oficial: GitHub Releases", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "anyelo888ra-ux/NEXUS-Launcher\nConsulta la última versión publicada, revisa las notas de cambios y verifica el APK antes de instalar.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onCheckNow,
                                    modifier = Modifier.testTag("check_updates_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Buscar actualizaciones")
                                }
                            }
                        }
                    }

                    UpdateCheckState.Checking -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("Consultando GitHub Releases API…", style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }

                    is UpdateCheckState.UpToDate -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("NEXUS está actualizado", style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    "Tienes la última versión disponible (v${updateState.currentVersion}).",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                OutlinedButton(onClick = onCheckNow) {
                                    Text("Volver a comprobar")
                                }
                            }
                        }
                    }

                    is UpdateCheckState.UpdateAvailable -> {
                        val rel = updateState.release
                        ReleaseDetailsCard(
                            release = rel,
                            footer = {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { onDownload(rel) },
                                        enabled = !rel.apkDownloadUrl.isNullOrBlank(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (rel.apkDownloadUrl != null) "Descargar APK" else "Sin APK")
                                    }
                                    OutlinedButton(onClick = { onPostpone(rel.versionName) }) {
                                        Text("Posponer")
                                    }
                                }
                            }
                        )
                    }

                    is UpdateCheckState.Downloading -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text("Descargando v${updateState.release.versionName}…", style = MaterialTheme.typography.titleMedium)
                                LinearProgressIndicator(
                                    progress = { updateState.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    "${updateState.progressPercent}% · ${String.format(Locale.US, "%.2f", updateState.bytesDownloaded / (1024.0 * 1024.0))} MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = onCancelDownload,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Cancelar descarga")
                                }
                            }
                        }
                    }

                    is UpdateCheckState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (updateState.hashVerified) Icons.Rounded.VerifiedUser else Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (updateState.hashVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (updateState.hashVerified) "APK verificado con SHA-256" else "APK válido (sin hash publicado)",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Text("Paquete: ${updateState.verifiedPackageName}", style = MaterialTheme.typography.labelSmall)
                                Text("Versión: v${updateState.verifiedVersionName}", style = MaterialTheme.typography.labelSmall)
                                Text("SHA-256: ${updateState.sha256.take(24)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = { onInstallApk(updateState.apkPath) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.InstallMobile, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Instalar con el sistema Android")
                                }
                            }
                        }
                    }

                    is UpdateCheckState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("No se pudo actualizar", style = MaterialTheme.typography.titleMedium)
                                }
                                Text(updateState.message, style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(onClick = onCheckNow) {
                                    Text("Reintentar")
                                }
                            }
                        }
                    }
                }

                // Direct GitHub Releases web button
                TextButton(
                    onClick = { onOpenGitHub("https://github.com/anyelo888ra-ux/NEXUS-Launcher/releases") },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Abrir repositorio en GitHub Releases")
                }
            }
        }
    }
}

@Composable
private fun ReleaseDetailsCard(
    release: UpdateReleaseInfo,
    footer: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp)
        ) {
            Text("Nueva versión disponible: ${release.tagName}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            val sizeLabel = if (release.apkSizeBytes > 0) {
                "${String.format(Locale.US, "%.2f", release.apkSizeBytes / (1024.0 * 1024.0))} MB"
            } else "Tamaño no indicado"
            Text(
                "Publicada: ${release.publishedAt} · $sizeLabel",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("Notas de cambios:", style = MaterialTheme.typography.labelLarge)
            Text(release.changelog, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(4.dp))
            footer()
        }
    }
}
