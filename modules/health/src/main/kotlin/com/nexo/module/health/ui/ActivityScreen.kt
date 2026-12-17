package com.nexo.module.health.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoEmptyState
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import com.nexo.module.health.domain.DataOrigin
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ActivityScreen(
    uiState: HealthUiState,
    onRequestActivityPermission: () -> Unit,
) {
    val activity = uiState.activity
    val hasActivityData = activity.steps != null ||
        activity.distanceMeters != null ||
        activity.activeMinutes != null

    NexoScreen(title = "Actividad") {
        if (!uiState.permissions.activityRecognitionGranted) {
            item {
                NexoCard {
                    NexoStatusBadge(
                        tone = NexoStatusTone.WARNING,
                        label = "Permiso requerido",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Permite el acceso a la actividad física para contar pasos, distancia y minutos activos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        FilledTonalButton(onClick = onRequestActivityPermission) {
                            Text(text = "Permitir")
                        }
                    }
                }
            }
        }

        item { NexoSectionLabel(text = "Hoy") }

        if (!hasActivityData) {
            item {
                NexoCard {
                    NexoEmptyState(
                        title = "Sin actividad registrada",
                        message = "Cuando haya lecturas disponibles, verás aquí tu resumen del día.",
                    )
                }
            }
        } else {
            item {
                NexoCard {
                    NexoDetailRow(
                        label = "Pasos",
                        value = formatSteps(activity.steps),
                    )
                    NexoDetailRow(
                        label = distanceLabel(activity.distanceOrigin),
                        value = formatDistance(activity.distanceMeters),
                    )
                    NexoDetailRow(
                        label = "Minutos activos",
                        value = formatMinutes(activity.activeMinutes),
                    )
                    NexoDetailRow(
                        label = "Origen de pasos",
                        value = originLabel(activity.stepsOrigin),
                    )
                }
            }
        }

        item { NexoSectionLabel(text = "Resumen diario") }
        item {
            NexoCard {
                val summary = buildDailySummary(
                    steps = activity.steps,
                    distanceMeters = activity.distanceMeters,
                    activeMinutes = activity.activeMinutes,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (activity.dateKey.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Fecha: ${activity.dateKey}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        val historyWithSteps = uiState.dailyHistory.mapNotNull { day ->
            day.steps?.let { day.dateKey to it }
        }
        if (historyWithSteps.size >= 2) {
            val avgSteps = historyWithSteps.map { it.second }.average().roundToInt()
            val todaySteps = activity.steps
            item { NexoSectionLabel(text = "Comparación semanal") }
            item {
                NexoCard {
                    NexoDetailRow(
                        label = "Promedio (historial)",
                        value = "$avgSteps pasos",
                    )
                    NexoDetailRow(
                        label = "Hoy",
                        value = formatSteps(todaySteps),
                    )
                    val comparison = when {
                        todaySteps == null -> "Sin datos de hoy para comparar."
                        todaySteps > avgSteps -> "Estás ${todaySteps - avgSteps} pasos por encima de tu promedio."
                        todaySteps < avgSteps -> "Estás ${avgSteps - todaySteps} pasos por debajo de tu promedio."
                        else -> "Estás justo en tu promedio."
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tone = when {
                            todaySteps == null -> NexoStatusTone.NEUTRAL
                            todaySteps >= avgSteps -> NexoStatusTone.OK
                            else -> NexoStatusTone.INFO
                        }
                        NexoStatusBadge(
                            tone = tone,
                            label = if (todaySteps != null && todaySteps >= avgSteps) "Al ritmo" else "En progreso",
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = comparison,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private fun distanceLabel(origin: DataOrigin): String = when (origin) {
    DataOrigin.SENSOR -> "Distancia (Sensor)"
    DataOrigin.ESTIMATED -> "Distancia (Estimado)"
    DataOrigin.UNAVAILABLE -> "Distancia"
}

private fun originLabel(origin: DataOrigin): String = when (origin) {
    DataOrigin.SENSOR -> "Sensor"
    DataOrigin.ESTIMATED -> "Estimado"
    DataOrigin.UNAVAILABLE -> "No disponible"
}

private fun formatSteps(steps: Int?): String = steps?.toString() ?: "—"

private fun formatMinutes(minutes: Int?): String = minutes?.let { "$it min" } ?: "—"

private fun formatDistance(meters: Double?): String {
    if (meters == null) return "—"
    return if (meters >= 1000.0) {
        String.format(Locale.getDefault(), "%.2f km", meters / 1000.0)
    } else {
        "${meters.roundToInt()} m"
    }
}

private fun buildDailySummary(
    steps: Int?,
    distanceMeters: Double?,
    activeMinutes: Int?,
): String {
    val parts = mutableListOf<String>()
    if (steps != null) parts += "$steps pasos"
    if (distanceMeters != null) parts += formatDistance(distanceMeters)
    if (activeMinutes != null) parts += "$activeMinutes min activos"
    return if (parts.isEmpty()) {
        "Todavía no hay datos suficientes para resumir tu día."
    } else {
        "Hoy registraste ${parts.joinToString(", ")}."
    }
}
