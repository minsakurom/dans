package com.nexo.wear.feature.options

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoMonogram
import com.nexo.core.designsystem.components.NexoScreen

@Composable
fun AboutRoute(
    viewModel: AppInfoViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AboutScreen(uiState = uiState, modifier = modifier)
}

/** Acerca de NEXO: marca, versión y datos técnicos básicos. */
@Composable
fun AboutScreen(
    uiState: AppInfoUiState,
    modifier: Modifier = Modifier,
) {
    NexoScreen(title = "Acerca de", modifier = modifier) {
        item {
            NexoCard {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    NexoMonogram(modifier = Modifier.size(44.dp))
                }
                Text(
                    text = "NEXO",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Base modular para Wear OS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            NexoCard {
                NexoDetailRow(
                    label = "Versión",
                    value = "${uiState.versionName} (${uiState.versionCode})",
                )
                NexoDetailRow(label = "Núcleo", value = uiState.coreVersion)
                NexoDetailRow(label = "API módulos", value = uiState.moduleApiVersion)
                NexoDetailRow(label = "Paquete", value = uiState.packageName)
                NexoDetailRow(
                    label = "Compilación",
                    value = if (uiState.debuggable) "Debug" else "Release",
                )
            }
        }
    }
}
