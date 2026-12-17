package com.nexo.module.health.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoEmptyState
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import com.nexo.core.designsystem.theme.NexoPalette
import com.nexo.module.health.domain.DailyHealthSummary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    uiState: HealthUiState,
) {
    val history = uiState.dailyHistory.sortedByDescending { it.dateKey }

    NexoScreen(title = "Historial") {
        if (history.isEmpty()) {
            item {
                NexoCard {
                    NexoEmptyState(
                        title = "Sin registros locales",
                        message = "Aún no hay historial de salud guardado en este reloj.",
                    )
                }
            }
        } else {
            item {
                NexoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NexoStatusBadge(
                            tone = NexoStatusTone.INFO,
                            label = "Datos locales",
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${history.size} día(s) guardado(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item { NexoSectionLabel(text = "Pasos semanales") }
            item {
                NexoCard {
                    WeeklyStepsBarChart(
                        days = history.take(7).sortedBy { it.dateKey },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Últimos 7 días (o menos si hay pocos registros)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item { NexoSectionLabel(text = "Registros diarios") }
            items(history) { day ->
                DailyHistoryCard(day = day)
            }
        }
    }
}

@Composable
private fun WeeklyStepsBarChart(
    days: List<DailyHealthSummary>,
    modifier: Modifier = Modifier,
) {
    val values = days.map { (it.steps ?: 0).coerceAtLeast(0) }
    val labels = days.map { shortDayLabel(it.dateKey) }
    val maxValue = (values.maxOrNull() ?: 0).coerceAtLeast(1)

    val barColor = MaterialTheme.colorScheme.primary
    val barTrackColor = NexoPalette.PrimaryContainer
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (values.isEmpty()) return@Canvas

            val count = values.size
            val gap = size.width * 0.04f
            val totalGap = gap * (count - 1).coerceAtLeast(0)
            val barWidth = ((size.width - totalGap) / count).coerceAtLeast(4f)
            val maxBarHeight = size.height * 0.92f
            val baselineY = size.height

            values.forEachIndexed { index, value ->
                val left = index * (barWidth + gap)
                val ratio = value.toFloat() / maxValue.toFloat()
                val barHeight = (maxBarHeight * ratio).coerceAtLeast(if (value > 0) 4f else 2f)

                // Track
                drawRoundRect(
                    color = barTrackColor,
                    topLeft = Offset(left, baselineY - maxBarHeight),
                    size = Size(barWidth, maxBarHeight),
                    cornerRadius = CornerRadius(barWidth / 3f, barWidth / 3f),
                )
                // Value bar
                drawRoundRect(
                    color = if (value > 0) barColor else barColor.copy(alpha = 0.25f),
                    topLeft = Offset(left, baselineY - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 3f, barWidth / 3f),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DailyHistoryCard(day: DailyHealthSummary) {
    NexoCard {
        Text(
            text = day.dateKey,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(2.dp))
        NexoDetailRow(
            label = "Pasos",
            value = day.steps?.toString() ?: "—",
        )
        NexoDetailRow(
            label = "Distancia",
            value = formatDistance(day.distanceMeters),
        )
        NexoDetailRow(
            label = "Último pulso",
            value = formatHeartRate(day.lastHeartRateBpm),
        )
    }
}

private fun shortDayLabel(dateKey: String): String {
    // Expected ISO format yyyy-MM-dd; show dd/MM for compactness.
    val parts = dateKey.split("-")
    return if (parts.size == 3) {
        "${parts[2]}/${parts[1]}"
    } else {
        dateKey.takeLast(5)
    }
}

private fun formatDistance(meters: Double?): String {
    if (meters == null) return "—"
    return if (meters >= 1000.0) {
        String.format(Locale.getDefault(), "%.2f km", meters / 1000.0)
    } else {
        "${meters.roundToInt()} m"
    }
}

private fun formatHeartRate(bpm: Int?): String {
    if (bpm == null) return "—"
    return "$bpm lpm"
}
