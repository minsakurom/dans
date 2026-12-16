package com.nexo.wear.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.diagnostics.NetworkTransport
import com.nexo.core.designsystem.components.NexoDetailRow
import com.nexo.core.designsystem.components.NexoHeader
import com.nexo.core.designsystem.components.NexoScreen
import com.nexo.core.designsystem.components.NexoSectionLabel
import com.nexo.core.designsystem.components.NexoStatusBadge
import com.nexo.core.designsystem.components.NexoStatusTone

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

/** Ajustes: información de la app, conectividad y preferencias persistidas. */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onHapticsChange: (Boolean) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onDiagnosticsLoggingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    NexoScreen(modifier = modifier) {
        item {
            NexoHeader("Ajustes")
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
            NexoSectionLabel(text = "APLICACIÓN")
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    NexoDetailRow(label = "Aplicación", value = uiState.appName)
                    NexoDetailRow(
                        label = "Versión instalada",
                        value = "${uiState.versionName} (${uiState.versionCode})",
                    )
                    NexoDetailRow(label = "Versión del núcleo", value = uiState.coreVersion)
                    NexoDetailRow(label = "API de módulos", value = uiState.moduleApiVersion)
                    NexoDetailRow(label = "Paquete", value = uiState.packageName)
                }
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
            SwitchButton(
                checked = uiState.hapticsEnabled,
                onCheckedChange = onHapticsChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Vibración háptica") },
                secondaryLabel = { Text("Vibración al interactuar con NEXO") },
            )
        }
        item {
            SwitchButton(
                checked = uiState.autoUpdateCheckEnabled,
                onCheckedChange = onAutoUpdateChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Buscar actualizaciones") },
                secondaryLabel = { Text("Preferencia preparada; sin efecto hasta la fase de actualizaciones") },
            )
        }
        item {
            SwitchButton(
                checked = uiState.diagnosticsLoggingEnabled,
                onCheckedChange = onDiagnosticsLoggingChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Registro de diagnóstico") },
                secondaryLabel = { Text("Guardar errores recientes saneados") },
            )
        }
    }
}

@Composable
private fun ConnectivityCard(
    connectivity: ConnectivityState,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NexoStatusBadge(
                tone = if (connectivity.isConnected) NexoStatusTone.OK else NexoStatusTone.NEUTRAL,
                label = if (connectivity.isConnected) "Conectado" else "Sin conexión",
            )
            Text(
                text = "NEXO funciona sin conexión.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp),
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
