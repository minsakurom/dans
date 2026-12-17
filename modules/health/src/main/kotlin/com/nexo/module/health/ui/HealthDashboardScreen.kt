package com.nexo.module.health.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoNavRow
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import com.nexo.module.health.domain.ActivityCalculator
import com.nexo.module.health.domain.DataFreshness
import com.nexo.module.health.domain.DataOrigin
import com.nexo.module.health.domain.HealthServicesStatus
import java.util.Locale

@Composable
fun HealthDashboardScreen(
    uiState: HealthUiState,
    onOpenHeartRate: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (statusTone, statusLabel) = when (uiState.serviceStatus) {
        HealthServicesStatus.AVAILABLE -> NexoStatusTone.OK to "Servicios activos"
        HealthServicesStatus.PARTIAL -> NexoStatusTone.WARNING to "Acceso parcial"
        HealthServicesStatus.PERMISSION_REQUIRED -> NexoStatusTone.WARNING to "Faltan permisos"
        HealthServicesStatus.UNAVAILABLE -> NexoStatusTone.ERROR to "Sin sensores"
        HealthServicesStatus.MODULE_DISABLED -> NexoStatusTone.NEUTRAL to "Módulo inactivo"
    }

    val latestHr = uiState.heartRate.bpm ?: uiState.heartRateHistory.firstOrNull()?.bpm
    val hrFreshness = when {
        uiState.heartRate.bpm != null -> uiState.heartRate.freshness
        uiState.heartRateHistory.isNotEmpty() -> DataFreshness.HISTORICAL
        else -> DataFreshness.UNAVAILABLE
    }
    val hrText = if (latestHr != null) {
        "$latestHr lpm (${hrFreshness.shortLabel()})"
    } else {
        "No disponible"
    }

    val steps = uiState.activity.steps ?: uiState.dailyHistory.firstOrNull()?.steps
    val stepsFreshness = when {
        uiState.activity.steps != null -> uiState.activity.freshness
        uiState.dailyHistory.firstOrNull()?.steps != null -> DataFreshness.HISTORICAL
        else -> DataFreshness.UNAVAILABLE
    }
    val stepsText = if (steps != null) {
        "$steps (${stepsFreshness.shortLabel()})"
    } else {
        "No disponible"
    }

    val distanceMeters = uiState.activity.distanceMeters
        ?: steps?.let { ActivityCalculator.estimateDistanceMeters(it, uiState.preferences.strideLengthMeters) }
    val distanceOrigin = when {
        uiState.activity.distanceMeters != null -> uiState.activity.distanceOrigin
        distanceMeters != null -> DataOrigin.ESTIMATED
        else -> DataOrigin.UNAVAILABLE
    }
    val distanceText = if (distanceMeters != null) {
        val km = String.format(Locale.US, "%.2f km", distanceMeters / 1000.0)
        if (distanceOrigin == DataOrigin.ESTIMATED) "$km (est.)" else km
    } else {
        "No disponible"
    }

    val activeMin = uiState.activity.activeMinutes
        ?: steps?.let { ActivityCalculator.estimateActiveMinutes(it) }
    val activeText = activeMin?.let { "$it min" } ?: "No disponible"

    NexoScreen(title = "Nexo Health", modifier = modifier) {
        item {
            NexoCard {
                NexoStatusBadge(tone = statusTone, label = statusLabel)
                Spacer(Modifier.height(2.dp))
                NexoDetailRow(label = "Pulso", value = hrText)
                NexoDetailRow(label = "Pasos hoy", value = stepsText)
                NexoDetailRow(label = "Distancia", value = distanceText)
                NexoDetailRow(label = "Actividad", value = activeText)
            }
        }

        if (!uiState.permissions.bodySensorsGranted || !uiState.permissions.activityRecognitionGranted) {
            item {
                NexoCard {
                    Text(
                        text = "Permisos de salud pendientes para leer sensores en tiempo real.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Conceder permisos", maxLines = 1)
                    }
                }
            }
        }

        item { NexoSectionLabel(text = "SECCIONES") }

        item {
            NexoNavRow(
                title = "Frecuencia cardíaca",
                subtitle = latestHr?.let { "$it lpm · ${hrFreshness.shortLabel()}" } ?: "Medición y registro",
                icon = Icons.Filled.Favorite,
                onClick = onOpenHeartRate,
            )
        }
        item {
            NexoNavRow(
                title = "Actividad física",
                subtitle = steps?.let { "$it pasos hoy" } ?: "Pasos y distancia",
                icon = Icons.Filled.PlayArrow,
                onClick = onOpenActivity,
            )
        }
        item {
            NexoNavRow(
                title = "Historial",
                subtitle = "${uiState.dailyHistory.size} días guardados",
                icon = Icons.Filled.DateRange,
                onClick = onOpenHistory,
            )
        }
        item {
            NexoNavRow(
                title = "Health Insights",
                subtitle = "Tendencias y resumen",
                icon = Icons.Filled.Star,
                onClick = onOpenInsights,
            )
        }
        item {
            NexoNavRow(
                title = "Configuración",
                subtitle = "Permisos y datos locales",
                icon = Icons.Filled.Settings,
                onClick = onOpenSettings,
            )
        }
    }
}

internal fun DataFreshness.shortLabel(): String = when (this) {
    DataFreshness.LIVE -> "Actual"
    DataFreshness.RECENT -> "Reciente"
    DataFreshness.HISTORICAL -> "Histórico"
    DataFreshness.UNAVAILABLE -> "Sin datos"
}
