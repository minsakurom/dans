package com.nexo.wear.feature.modules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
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
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoEmptyState
import com.nexo.core.designsystem.components.NexoHeader
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone

@Composable
fun ModulesRoute(
    viewModel: ModulesViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ModulesScreen(
        uiState = uiState,
        onToggleModule = viewModel::setEnabled,
        onRefresh = viewModel::refresh,
        modifier = modifier,
    )
}

/**
 * Gestor de módulos: módulos instalados (con activación/desactivación e información) y módulos
 * disponibles en el catálogo. Estado vacío con el mensaje exacto definido por producto.
 */
@Composable
fun ModulesScreen(
    uiState: ModulesUiState,
    onToggleModule: (moduleId: String, enabled: Boolean) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NexoScreen(modifier = modifier) {
        item {
            NexoHeader("Módulos")
        }

        uiState.feedback?.let { message ->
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

        item {
            NexoSectionLabel(text = "INSTALADOS")
        }

        if (uiState.installed.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    NexoEmptyState(
                        icon = Icons.AutoMirrored.Filled.List,
                        title = "Sin módulos instalados",
                        message = EMPTY_MODULES_MESSAGE,
                    )
                }
            }
        } else {
            items(uiState.installed, key = { it.id }) { module ->
                ModuleCard(
                    item = module,
                    onToggle = { enabled -> onToggleModule(module.id, enabled) },
                )
            }
        }

        item {
            NexoSectionLabel(text = "DISPONIBLES")
        }

        if (uiState.available.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Catálogo vacío",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Todavía no hay módulos disponibles para instalar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(uiState.available, key = { it.id }) { module ->
                AvailableModuleCard(module)
            }
        }

        item {
            Button(
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Actualizar lista")
            }
        }
    }
}

@Composable
private fun ModuleCard(
    item: ModuleItemUi,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = when {
        item.failed -> NexoStatusTone.ERROR
        item.enabled -> NexoStatusTone.OK
        else -> NexoStatusTone.NEUTRAL
    }
    val statusLabel = when {
        item.failed -> "Con fallo"
        item.enabled -> "Activado"
        else -> "Desactivado"
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                NexoStatusBadge(tone = tone, label = statusLabel)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            NexoDetailRow(label = "Versión", value = item.version)
            NexoDetailRow(label = "Autor", value = item.author)
            NexoDetailRow(label = "API de módulos", value = item.apiVersion)
            NexoDetailRow(label = "Origen", value = item.originLabel)
            NexoDetailRow(label = "Identificador", value = item.id)
            if (item.capabilities.isNotEmpty()) {
                NexoDetailRow(label = "Capacidades", value = item.capabilities.joinToString(", "))
            }
            item.lastError?.let { error ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Último error: $error",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(6.dp))
            SwitchButton(
                checked = item.enabled,
                onCheckedChange = onToggle,
                enabled = !item.busy,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (item.enabled) "Módulo activado" else "Módulo desactivado") },
            )
        }
    }
}

@Composable
private fun AvailableModuleCard(
    module: AvailableModuleUi,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = module.name,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                NexoStatusBadge(tone = NexoStatusTone.INFO, label = "Próximamente")
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = module.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            NexoDetailRow(label = "Última versión", value = module.latestVersion)
            NexoDetailRow(label = "Instalación", value = "No disponible en esta fase")
        }
    }
}
