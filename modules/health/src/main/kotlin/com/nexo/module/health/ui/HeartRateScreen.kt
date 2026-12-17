package com.nexo.module.health.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoEmptyState
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import com.nexo.module.health.domain.DataFreshness
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HeartRateScreen(
    uiState: HealthUiState,
    onStartMeasure: () -> Unit,
    onStopMeasure: () -> Unit,
    onRequestBodySensors: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) {
        onDispose {
            onStopMeasure()
        }
    }

    val hr = uiState.heartRate
    val latestSample = uiState.heartRateHistory.firstOrNull()
    val displayBpm = hr.bpm ?: latestSample?.bpm
    val displayTimestamp = hr.timestampMillis ?: latestSample?.timestampMillis
    val freshness = when {
        hr.bpm != null -> hr.freshness
        latestSample != null -> DataFreshness.HISTORICAL
        else -> DataFreshness.UNAVAILABLE
    }

    NexoScreen(title = "Pulso", modifier = modifier) {
        if (!uiState.permissions.bodySensorsGranted) {
            item {
                NexoCard {
                    NexoStatusBadge(tone = NexoStatusTone.WARNING, label = "Permiso requerido")
                    Text(
                        text = "Nexo Health usa el permiso de sensores corporales solo para leer tu frecuencia cardíaca cuando lo solicitas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = onRequestBodySensors,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Permitir sensor", maxLines = 1)
                    }
                }
            }
        }

        item {
            NexoCard {
                NexoStatusBadge(
                    tone = when {
                        hr.isMeasuring -> NexoStatusTone.INFO
                        displayBpm != null -> NexoStatusTone.OK
                        else -> NexoStatusTone.NEUTRAL
                    },
                    label = if (hr.isMeasuring) "Midiendo..." else freshness.shortLabel(),
                )
                NexoDetailRow(
                    label = "Última lectura",
                    value = displayBpm?.let { "$it lpm" } ?: "No disponible",
                )
                NexoDetailRow(
                    label = "Fecha",
                    value = displayTimestamp?.let(::formatTimestamp) ?: "Sin registro",
                )
            }
        }

        if (uiState.permissions.bodySensorsGranted) {
            item {
                if (!hr.sensorSupported && uiState.capabilities.checked) {
                    NexoCard {
                        Text(
                            text = "Este reloj no reporta soporte de medición puntual de pulso en Health Services.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (hr.isMeasuring) {
                    OutlinedButton(
                        onClick = onStopMeasure,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Detener medición", maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = onStartMeasure,
                        enabled = uiState.moduleEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Medir ahora", maxLines = 1)
                    }
                }
            }
        }

        item { NexoSectionLabel(text = "HISTORIAL RECIENTE") }

        if (uiState.heartRateHistory.isEmpty()) {
            item {
                NexoEmptyState(
                    title = "Sin mediciones",
                    message = "Aún no hay lecturas guardadas localmente.",
                )
            }
        } else {
            items(uiState.heartRateHistory.take(8), key = { "${it.timestampMillis}-${it.bpm}" }) { sample ->
                NexoCard {
                    NexoDetailRow(
                        label = formatTimestamp(sample.timestampMillis),
                        value = "${sample.bpm} lpm",
                    )
                }
            }
        }

        item {
            NexoCard {
                Text(
                    text = "Aviso: dato informativo de actividad. No constituye un diagnóstico médico.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun formatTimestamp(millis: Long): String {
    val formatter = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
    return formatter.format(Date(millis))
}
