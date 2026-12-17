package com.nexo.module.health.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoEmptyState
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import com.nexo.module.health.domain.HealthInsight
import com.nexo.module.health.domain.InsightCategory

@Composable
fun InsightsScreen(
    uiState: HealthUiState,
    modifier: Modifier = Modifier,
) {
    NexoScreen(title = "Health Insights", modifier = modifier) {
        if (uiState.insights.isEmpty()) {
            item {
                NexoEmptyState(
                    title = "Sin análisis aún",
                    message = "Los resúmenes aparecerán cuando existan registros locales de actividad.",
                )
            }
        } else {
            items(uiState.insights, key = { it.id }) { insight ->
                InsightCard(insight)
            }
        }
    }
}

@Composable
private fun InsightCard(
    insight: HealthInsight,
    modifier: Modifier = Modifier,
) {
    NexoCard(modifier = modifier) {
        NexoStatusBadge(
            tone = insight.category.tone(),
            label = insight.category.displayLabel(),
        )
        Text(
            text = insight.title,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = insight.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun InsightCategory.tone(): NexoStatusTone = when (this) {
    InsightCategory.TREND -> NexoStatusTone.INFO
    InsightCategory.COMPARISON -> NexoStatusTone.OK
    InsightCategory.MOVEMENT -> NexoStatusTone.INFO
    InsightCategory.REMINDER -> NexoStatusTone.WARNING
    InsightCategory.NOTICE -> NexoStatusTone.NEUTRAL
}

private fun InsightCategory.displayLabel(): String = when (this) {
    InsightCategory.TREND -> "Tendencia"
    InsightCategory.COMPARISON -> "Comparativa"
    InsightCategory.MOVEMENT -> "Movimiento"
    InsightCategory.REMINDER -> "Recordatorio"
    InsightCategory.NOTICE -> "Aviso"
}
