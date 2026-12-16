package com.nexo.wear.feature.diagnostics

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.contracts.diagnostics.DiagnosticItem
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.contracts.diagnostics.DiagnosticsSnapshot
import com.nexo.core.contracts.diagnostics.ErrorRecord
import com.nexo.core.contracts.diagnostics.ServiceDiagnostic
import com.nexo.core.contracts.diagnostics.ServiceState
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoFooterLink
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsRoute(
    viewModel: DiagnosticsViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DiagnosticsScreen(
        uiState = uiState,
        onRefresh = viewModel::refresh,
        modifier = modifier,
    )
}

/** Diagnóstico: núcleo, almacenamiento, registro de módulos, servicios y errores recientes. */
@Composable
fun DiagnosticsScreen(
    uiState: DiagnosticsUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NexoScreen(title = "Diagnóstico", modifier = modifier) {
        uiState.error?.let { message ->
            item {
                NexoCard {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        val snapshot = uiState.snapshot
        if (snapshot == null) {
            item {
                NexoCard {
                    Text(
                        text = "Recopilando estado…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            return@NexoScreen
        }

        item {
            OverallCard(snapshot)
        }

        item {
            NexoSectionLabel(text = "NÚCLEO")
        }
        item {
            DiagnosticItemCard(snapshot.core)
        }

        item {
            NexoSectionLabel(text = "ALMACENAMIENTO")
        }
        item {
            DiagnosticItemCard(snapshot.storage)
        }

        item {
            NexoSectionLabel(text = "REGISTRO DE MÓDULOS")
        }
        item {
            DiagnosticItemCard(snapshot.registry)
        }

        item {
            NexoSectionLabel(text = "SERVICIOS")
        }
        items(snapshot.services, key = { it.id }) { service ->
            ServiceCard(service)
        }

        item {
            NexoSectionLabel(text = "ERRORES RECIENTES")
        }
        if (snapshot.errors.isEmpty()) {
            item {
                NexoCard {
                    Text(
                        text = "Sin errores registrados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            items(snapshot.errors) { error ->
                ErrorCard(error)
            }
        }

        item {
            NexoFooterLink(
                text = if (uiState.refreshing) "Actualizando…" else "Actualizar diagnóstico",
                onClick = onRefresh,
            )
        }
    }
}

@Composable
private fun OverallCard(
    snapshot: DiagnosticsSnapshot,
    modifier: Modifier = Modifier,
) {
    val tone = when (snapshot.overallStatus) {
        DiagnosticStatus.OK -> NexoStatusTone.OK
        DiagnosticStatus.WARNING -> NexoStatusTone.WARNING
        DiagnosticStatus.ERROR -> NexoStatusTone.ERROR
    }
    val label = when (snapshot.overallStatus) {
        DiagnosticStatus.OK -> "Operativo"
        DiagnosticStatus.WARNING -> "Con avisos"
        DiagnosticStatus.ERROR -> "Con errores"
    }
    NexoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Estado general",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            NexoStatusBadge(tone = tone, label = label)
        }
        Text(
            text = "NEXO ${snapshot.appInfo.versionName} · Núcleo ${snapshot.appInfo.coreVersion}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = formatTime(snapshot.generatedAtEpochMillis),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DiagnosticItemCard(
    item: DiagnosticItem,
    modifier: Modifier = Modifier,
) {
    val (tone, label) = when (item.status) {
        DiagnosticStatus.OK -> NexoStatusTone.OK to "Correcto"
        DiagnosticStatus.WARNING -> NexoStatusTone.WARNING to "Aviso"
        DiagnosticStatus.ERROR -> NexoStatusTone.ERROR to "Error"
    }
    NexoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            NexoStatusBadge(tone = tone, label = label)
        }
        Text(
            text = item.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        item.details.forEach { detail ->
            NexoDetailRow(label = detail.label, value = detail.value)
        }
    }
}

@Composable
private fun ServiceCard(
    service: ServiceDiagnostic,
    modifier: Modifier = Modifier,
) {
    val (tone, label) = when (service.state) {
        ServiceState.OPERATIONAL -> NexoStatusTone.OK to "Operativo"
        ServiceState.DEGRADED -> NexoStatusTone.WARNING to "Parcial"
        ServiceState.UNAVAILABLE -> NexoStatusTone.NEUTRAL to "No disponible"
        ServiceState.PLANNED -> NexoStatusTone.INFO to "Planificado"
    }
    NexoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = service.name,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            NexoStatusBadge(tone = tone, label = label)
        }
        Text(
            text = service.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ErrorCard(
    error: ErrorRecord,
    modifier: Modifier = Modifier,
) {
    NexoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = error.code,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${error.source} · ${formatTime(error.timestampEpochMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
        Text(
            text = error.message,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
