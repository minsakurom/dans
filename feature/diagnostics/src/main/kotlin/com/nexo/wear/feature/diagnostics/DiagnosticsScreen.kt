package com.nexo.wear.feature.diagnostics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.contracts.diagnostics.DiagnosticItem
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.contracts.diagnostics.DiagnosticsSnapshot
import com.nexo.core.contracts.diagnostics.ErrorRecord
import com.nexo.core.contracts.diagnostics.ServiceDiagnostic
import com.nexo.core.contracts.diagnostics.ServiceState
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoHeader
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
    NexoScreen(modifier = modifier) {
        item {
            NexoHeader("Diagnóstico")
        }

        uiState.error?.let { message ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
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
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Recopilando estado…",
                        style = MaterialTheme.typography.bodySmall,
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
                Card(modifier = Modifier.fillMaxWidth()) {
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
            Button(
                onClick = onRefresh,
                enabled = !uiState.refreshing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (uiState.refreshing) "Actualizando…" else "Actualizar diagnóstico")
            }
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
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Estado general",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            NexoStatusBadge(tone = tone, label = label)
            Spacer(Modifier.height(6.dp))
            NexoDetailRow(label = "Aplicación", value = snapshot.appInfo.versionName)
            NexoDetailRow(label = "Núcleo", value = snapshot.appInfo.coreVersion.toString())
            NexoDetailRow(
                label = "Conectividad",
                value = if (snapshot.connectivity.isConnected) "Conectado" else "Sin conexión",
            )
            NexoDetailRow(label = "Generado", value = formatTime(snapshot.generatedAtEpochMillis))
        }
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
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                NexoStatusBadge(tone = tone, label = label)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
            if (item.details.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                item.details.forEach { detail ->
                    NexoDetailRow(label = detail.label, value = detail.value)
                }
            }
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
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                NexoStatusBadge(tone = tone, label = label)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = service.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ErrorCard(
    error: ErrorRecord,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
            Spacer(Modifier.height(2.dp))
            Text(
                text = error.message,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
