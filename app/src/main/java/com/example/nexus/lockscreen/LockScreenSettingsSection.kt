package com.example.nexus.lockscreen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.nexus.core.model.LauncherSettings
import com.example.nexus.core.model.LockScreenClockStyle

@Composable
fun LockScreenSettingsSection(
    settings: LauncherSettings,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSetPin: (String) -> Unit,
    onClearPin: () -> Unit,
    onTestLockScreen: () -> Unit
) {
    val hasPin = settings.lockScreenPinHash.isNotBlank() && settings.lockScreenPinSalt.isNotBlank()
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinDialogError by remember { mutableStateOf<String?>(null) }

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
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Pantalla de bloqueo NEXUS",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Pantalla de bloqueo NEXUS",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Activar pantalla de bloqueo NEXUS", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.lockScreenEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(lockScreenEnabled = v) } },
                    modifier = Modifier.testTag("lock_settings_enabled_switch")
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Bloquear al apagar la pantalla", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.lockScreenOnWake,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(lockScreenOnWake = v) } },
                    enabled = settings.lockScreenEnabled,
                    modifier = Modifier.testTag("lock_settings_on_wake_switch")
                )
            }

            Text("Estilo del reloj en bloqueo", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LockScreenClockStyle.entries) { style ->
                    FilterChip(
                        selected = settings.lockScreenClockStyle == style,
                        onClick = { onUpdateSettings { it.copy(lockScreenClockStyle = style) } },
                        label = { Text(style.label) }
                    )
                }
            }

            OutlinedTextField(
                value = settings.lockScreenOwnerText,
                onValueChange = { raw ->
                    val trimmed = raw.take(64)
                    onUpdateSettings { it.copy(lockScreenOwnerText = trimmed) }
                },
                label = { Text("Mensaje en pantalla de bloqueo") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lock_settings_owner_input")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mostrar pulso del dispositivo (batería, RAM, red)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.lockScreenShowDevicePulse,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(lockScreenShowDevicePulse = v) } }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mostrar accesos rápidos inferiores", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.lockScreenShowQuickActions,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(lockScreenShowQuickActions = v) } }
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        pinInput = ""
                        pinConfirm = ""
                        pinDialogError = null
                        showPinDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lock_settings_pin_button")
                ) {
                    Icon(
                        imageVector = if (hasPin) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasPin) "Cambiar PIN" else "Configurar PIN")
                }

                if (hasPin) {
                    OutlinedButton(
                        onClick = onClearPin,
                        modifier = Modifier.testTag("lock_settings_clear_pin_button")
                    ) {
                        Text("Quitar PIN")
                    }
                }
            }

            Button(
                onClick = onTestLockScreen,
                enabled = settings.lockScreenEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lock_settings_preview_button")
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Probar pantalla de bloqueo ahora")
            }

            Text(
                text = "Nota: esta es la pantalla de bloqueo visual de NEXUS Launcher (no sustituye el Keyguard criptográfico del sistema). En VMs con root (VMware/VirtualBox) puedes desactivar la pantalla básica de Android con: adb shell locksettings set-disabled true",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (hasPin) "Cambiar PIN de bloqueo" else "Configurar PIN de 4 dígitos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { v ->
                            if (v.length <= 4 && v.all { it.isDigit() }) {
                                pinInput = v
                                pinDialogError = null
                            }
                        },
                        label = { Text("Nuevo PIN (4 dígitos)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pinConfirm,
                        onValueChange = { v ->
                            if (v.length <= 4 && v.all { it.isDigit() }) {
                                pinConfirm = v
                                pinDialogError = null
                            }
                        },
                        label = { Text("Confirmar PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinDialogError != null) {
                        Text(
                            text = pinDialogError ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            pinInput.length != 4 -> pinDialogError = "El PIN debe tener exactamente 4 dígitos."
                            pinInput != pinConfirm -> pinDialogError = "Los PIN no coinciden."
                            else -> {
                                onSetPin(pinInput)
                                showPinDialog = false
                            }
                        }
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
