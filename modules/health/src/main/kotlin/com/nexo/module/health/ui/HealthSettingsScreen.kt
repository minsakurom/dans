package com.nexo.module.health.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoSwitchRow

@Composable
fun HealthSettingsScreen(
    uiState: HealthUiState,
    onTogglePassiveTracking: (Boolean) -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onChangeReminderInterval: (Int) -> Unit,
    onRequestPermissions: () -> Unit,
    onClearData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissions = uiState.permissions
    val prefs = uiState.preferences

    NexoScreen(title = "Configuración", modifier = modifier) {
        uiState.feedback?.let { msg ->
            item {
                NexoCard {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item { NexoSectionLabel(text = "PERMISOS") }

        item {
            NexoCard {
                NexoDetailRow(
                    label = "Sensores corporales",
                    value = if (permissions.bodySensorsGranted) "Concedido" else "Pendiente",
                )
                NexoDetailRow(
                    label = "Actividad física",
                    value = if (permissions.activityRecognitionGranted) "Concedido" else "Pendiente",
                )
                if (!permissions.bodySensorsGranted || !permissions.activityRecognitionGranted) {
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Solicitar permisos", maxLines = 1)
                    }
                }
            }
        }

        item { NexoSectionLabel(text = "SEGUIMIENTO") }

        item {
            NexoSwitchRow(
                checked = prefs.passiveTrackingEnabled,
                onCheckedChange = onTogglePassiveTracking,
                label = "Lectura pasiva",
                secondaryLabel = "Actualiza pasos y distancia del reloj sin encender el sensor de pulso",
            )
        }

        item {
            NexoSwitchRow(
                checked = prefs.reminder.enabled,
                onCheckedChange = onToggleReminder,
                label = "Recordatorios",
                secondaryLabel = "Cada ${prefs.reminder.intervalMinutes} min cuando el módulo esté activo",
            )
        }

        if (prefs.reminder.enabled) {
            item {
                NexoCard {
                    Text(
                        text = "Intervalo (min)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(30, 60, 120).forEach { minutes ->
                            val selected = prefs.reminder.intervalMinutes == minutes
                            if (selected) {
                                Button(
                                    onClick = { onChangeReminderInterval(minutes) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("$minutes", maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onChangeReminderInterval(minutes) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("$minutes", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { NexoSectionLabel(text = "DATOS LOCALES") }

        item {
            NexoCard {
                Text(
                    text = "Todos los registros se guardan únicamente en este reloj.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onClearData,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Borrar datos locales",
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
