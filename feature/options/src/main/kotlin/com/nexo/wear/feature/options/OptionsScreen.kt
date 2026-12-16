package com.nexo.wear.feature.options

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nexo.core.designsystem.components.NexoNavRow
import com.nexo.core.designsystem.components.NexoScreen

/**
 * Pantalla de opciones: único punto de entrada al resto de NEXO.
 *
 * La portada (módulos) queda limpia; ajustes, preferencias, diagnóstico, actualizaciones e
 * información de la aplicación viven aquí.
 */
@Composable
fun OptionsScreen(
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NexoScreen(title = "Opciones", modifier = modifier) {
        item {
            NexoNavRow(
                title = "Ajustes",
                subtitle = "Preferencias y conectividad",
                icon = Icons.Filled.Settings,
                onClick = onOpenSettings,
            )
        }
        item {
            NexoNavRow(
                title = "Diagnóstico",
                subtitle = "Estado del núcleo y servicios",
                icon = Icons.Filled.Build,
                onClick = onOpenDiagnostics,
            )
        }
        item {
            NexoNavRow(
                title = "Actualizaciones",
                subtitle = "Versión y canal",
                icon = Icons.Filled.Refresh,
                onClick = onOpenUpdates,
            )
        }
        item {
            NexoNavRow(
                title = "Acerca de",
                subtitle = "Información de NEXO",
                icon = Icons.Filled.Info,
                onClick = onOpenAbout,
            )
        }
    }
}
