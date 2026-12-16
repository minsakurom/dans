package com.nexo.wear.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.diagnostics.NetworkTransport
import com.nexo.core.designsystem.components.NexoCard
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone
import com.nexo.core.designsystem.components.NexoSwitchRow

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        uiState = uiState,
        onHapticsChange = viewModel::setHapticsEnabled,
        onAutoUpdateChange = viewModel::setAutoUpdateCheckEnabled,
        onDiagnosticsLoggingChange = viewModel::setDiagnosticsLoggingEnabled,
        modifier = modifier,
    )
}

/** Ajustes: versión de la app, conectividad y preferencias persistidas. */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onHapticsChange: (Boolean) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onDiagnosticsLoggingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    NexoScreen(title = "Ajustes", modifier = modifier) {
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

        item {
            NexoSectionLabel(text = "APLICACIÓN")
        }
        item {
            NexoCard {
                NexoDetailRow(label = "Versión", value = "${uiState.versionName} (${uiState.versionCode})")
                NexoDetailRow(label = "Núcleo", value = uiState.coreVersion)
                NexoDetailRow(label = "API módulos", value = uiState.moduleApiVersion)
                NexoDetailRow(label = "Paquete", value = uiState.packageName)
            }
        }

        item {
            NexoSectionLabel(text = "CONECTIVIDAD")
        }
        item {
            ConnectivityCard(uiState.connectivity)
        }

        item {
            NexoSectionLabel(text = "PREFERENCIAS")
        }
        item {
            NexoSwitchRow(
                checked = uiState.hapticsEnabled,
                onCheckedChange = onHapticsChange,
                label = "Vibración",
                secondaryLabel = "Al tocar la pantalla",
            )
        }
        item {
            NexoSwitchRow(
                checked = uiState.autoUpdateCheckEnabled,
                onCheckedChange = onAutoUpdateChange,
                label = "Actualizaciones",
                secondaryLabel = "Comprobar al abrir NEXO",
            )
        }
        item {
            NexoSwitchRow(
                checked = uiState.diagnosticsLoggingEnabled,
                onCheckedChange = onDiagnosticsLoggingChange,
                label = "Registro local",
                secondaryLabel = "Guardar errores recientes",
            )
        }
    }
}

@Composable
private fun ConnectivityCard(
    connectivity: ConnectivityState,
    modifier: Modifier = Modifier,
) {
    NexoCard(modifier = modifier) {
        NexoStatusBadge(
            tone = if (connectivity.isConnected) NexoStatusTone.OK else NexoStatusTone.NEUTRAL,
            label = if (connectivity.isConnected) "Conectado" else "Sin conexión",
            modifier = Modifier.fillMaxWidth(),
        )
        NexoDetailRow(label = "Transporte", value = connectivity.transport.displayName())
        NexoDetailRow(
            label = "Internet validada",
            value = if (connectivity.isConnected) yesNo(connectivity.isInternetValidated) else "No aplica",
        )
        NexoDetailRow(
            label = "Red de pago",
            value = if (connectivity.isConnected) yesNo(connectivity.isMetered) else "No aplica",
        )
    }
}

private fun yesNo(value: Boolean): String = if (value) "Sí" else "No"

private fun NetworkTransport.displayName(): String = when (this) {
    NetworkTransport.NONE -> "Ninguna"
    NetworkTransport.WIFI -> "Wi-Fi"
    NetworkTransport.CELLULAR -> "Red móvil"
    NetworkTransport.ETHERNET -> "Ethernet"
    NetworkTransport.BLUETOOTH -> "Bluetooth"
    NetworkTransport.OTHER -> "Otra"
}
