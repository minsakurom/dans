package com.nexo.wear.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.designsystem.components.NexoHeader
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Settings

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onOpenModules: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        uiState = uiState,
        onOpenModules = onOpenModules,
        onOpenSettings = onOpenSettings,
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier,
    )
}

/** Pantalla de inicio: estado general, número de módulos y acceso a las secciones. */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onOpenModules: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = when (uiState.overallStatus) {
        DiagnosticStatus.OK -> NexoStatusTone.OK
        DiagnosticStatus.WARNING -> NexoStatusTone.WARNING
        DiagnosticStatus.ERROR -> NexoStatusTone.ERROR
    }
    val statusLabel = when (uiState.overallStatus) {
        DiagnosticStatus.OK -> "Todo en orden"
        DiagnosticStatus.WARNING -> "Avisos menores"
        DiagnosticStatus.ERROR -> "Requiere atención"
    }
    val statusDetail = when {
        !uiState.initialized -> "Iniciando el núcleo de NEXO…"
        uiState.failedModuleCount > 0 -> "${uiState.failedModuleCount} módulo(s) con fallos aislados"
        uiState.installedModuleCount == 0 -> "Núcleo operativo, listo para ampliarse"
        else -> "${uiState.enabledModuleCount} de ${uiState.installedModuleCount} módulos activos"
    }

    NexoScreen(modifier = modifier) {
        item {
            NexoHeader("NEXO")
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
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
                    NexoStatusBadge(tone = tone, label = statusLabel)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "NEXO ${uiState.appVersion} · Núcleo ${uiState.coreVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Funciona sin conexión",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        item {
            NexoSectionLabel(text = "SECCIONES")
        }
        item {
            HomeEntryCard(
                title = "Módulos",
                subtitle = when (uiState.installedModuleCount) {
                    0 -> "Sin módulos instalados"
                    1 -> "1 módulo instalado"
                    else -> "${uiState.installedModuleCount} módulos instalados"
                },
                icon = Icons.AutoMirrored.Filled.List,
                onClick = onOpenModules,
            )
        }
        item {
            HomeEntryCard(
                title = "Ajustes",
                subtitle = "Preferencias, versión y conectividad",
                icon = Icons.Filled.Settings,
                onClick = onOpenSettings,
            )
        }
        item {
            HomeEntryCard(
                title = "Diagnóstico",
                subtitle = "Núcleo, almacenamiento y servicios",
                icon = Icons.Filled.Build,
                onClick = onOpenDiagnostics,
            )
        }
    }
}

@Composable
private fun HomeEntryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
