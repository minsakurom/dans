package com.nexo.wear.feature.modules

import androidx.compose.foundation.layout.PaddingValues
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
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoEmptyState
import com.nexo.core.designsystem.components.NexoFooterLink
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import com.nexo.core.designsystem.components.NexoSwitchRow

@Composable
fun ModulesRoute(
    viewModel: ModulesViewModel,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier,
    openableModuleIds: Set<String> = emptySet(),
    onOpenModule: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ModulesScreen(
        uiState = uiState,
        onToggleModule = viewModel::setEnabled,
        onOpenOptions = onOpenOptions,
        openableModuleIds = openableModuleIds,
        onOpenModule = onOpenModule,
        modifier = modifier,
    )
}

/**
 * Portada de NEXO: módulos instalados y disponibles.
 *
 * Es una pantalla deliberadamente limpia: título, lista de módulos y un acceso discreto al final
 * ("Más opciones") que concentra ajustes, diagnóstico, actualizaciones y acerca de.
 * Cuando no hay módulos instalados se muestra el estado vacío con el mensaje exacto de producto.
 */
@Composable
fun ModulesScreen(
    uiState: ModulesUiState,
    onToggleModule: (moduleId: String, enabled: Boolean) -> Unit,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier,
    openableModuleIds: Set<String> = emptySet(),
    onOpenModule: (String) -> Unit = {},
) {
    NexoScreen(
        title = "Módulos",
        modifier = modifier,
        footer = {
            NexoFooterLink(
                text = "Más opciones",
                onClick = onOpenOptions,
            )
        },
    ) {
        uiState.feedback?.let { message ->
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

        if (uiState.installed.isEmpty()) {
            item {
                NexoEmptyState(
                    title = "Sin módulos instalados",
                    message = EMPTY_MODULES_MESSAGE,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        } else {
            item {
                NexoSectionLabel(text = "INSTALADOS")
            }
            items(uiState.installed, key = { it.id }) { module ->
                ModuleCard(
                    item = module,
                    canOpen = module.enabled && module.id in openableModuleIds,
                    onOpen = { onOpenModule(module.id) },
                    onToggle = { enabled -> onToggleModule(module.id, enabled) },
                )
            }
        }

        if (uiState.available.isNotEmpty()) {
            item {
                NexoSectionLabel(text = "DISPONIBLES")
            }
            items(uiState.available, key = { it.id }) { module ->
                AvailableModuleCard(module)
            }
        }
    }
}

@Composable
private fun ModuleCard(
    item: ModuleItemUi,
    canOpen: Boolean,
    onOpen: () -> Unit,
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

    NexoCard(modifier = modifier) {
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
            Spacer(Modifier.width(6.dp))
            NexoStatusBadge(tone = tone, label = statusLabel)
        }
        Text(
            text = item.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        item.lastError?.let { error ->
            Text(
                text = "Último error: $error",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        NexoSwitchRow(
            checked = item.enabled,
            onCheckedChange = onToggle,
            label = if (item.enabled) "Activado" else "Desactivado",
            secondaryLabel = "v${item.version} · API ${item.apiVersion}",
            enabled = !item.busy,
        )
        if (canOpen) {
            Button(
                onClick = onOpen,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Abrir", maxLines = 1)
            }
        }
    }
}

@Composable
private fun AvailableModuleCard(
    module: AvailableModuleUi,
    modifier: Modifier = Modifier,
) {
    NexoCard(modifier = modifier) {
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
            Spacer(Modifier.width(6.dp))
            NexoStatusBadge(tone = NexoStatusTone.INFO, label = "Próximamente")
        }
        Text(
            text = module.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Versión ${module.latestVersion}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
