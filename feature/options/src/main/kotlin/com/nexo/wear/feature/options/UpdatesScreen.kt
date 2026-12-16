package com.nexo.wear.feature.options

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoScreen

@Composable
fun UpdatesRoute(
    viewModel: AppInfoViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    UpdatesScreen(uiState = uiState, modifier = modifier)
}

/**
 * Actualizaciones: estado informativo de la versión instalada.
 *
 * En esta fase el sistema de actualizaciones solo existe como contrato; la pantalla lo comunica
 * con honestidad y sin simular comprobaciones.
 */
@Composable
fun UpdatesScreen(
    uiState: AppInfoUiState,
    modifier: Modifier = Modifier,
) {
    NexoScreen(title = "Actualizaciones", modifier = modifier) {
        item {
            NexoCard {
                NexoDetailRow(
                    label = "Instalada",
                    value = "${uiState.versionName} (${uiState.versionCode})",
                )
                NexoDetailRow(label = "Canal", value = "Estable")
                NexoDetailRow(label = "Comprobación", value = "No disponible")
            }
        }
        item {
            NexoCard {
                Text(
                    text = "La búsqueda y descarga de actualizaciones llegará en una próxima versión de NEXO.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
