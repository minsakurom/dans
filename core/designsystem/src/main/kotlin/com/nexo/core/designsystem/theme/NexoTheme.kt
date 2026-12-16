package com.nexo.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/**
 * Paleta de NEXO.
 *
 * Diseño sobrio y oscuro, pensado para pantallas circulares AMOLED: fondos casi negros, un acento
 * verde-azulado poco saturado y colores de estado suaves. El tema es un punto de personalización
 * aislado: cambiar estos valores (o sustituir [NexoTheme]) cambia toda la aplicación.
 */
object NexoPalette {
    val Primary = Color(0xFF8FD6C8)
    val PrimaryDim = Color(0xFF63B3A5)
    val PrimaryContainer = Color(0xFF1D4A43)
    val OnPrimary = Color(0xFF0B3530)
    val OnPrimaryContainer = Color(0xFFC5F2E9)

    val Secondary = Color(0xFFB4CBC5)
    val SecondaryDim = Color(0xFF8FA8A2)
    val SecondaryContainer = Color(0xFF2A403C)
    val OnSecondary = Color(0xFF203531)
    val OnSecondaryContainer = Color(0xFFD0E8E2)

    val Tertiary = Color(0xFFAEC6E8)
    val TertiaryDim = Color(0xFF8DA8CC)
    val TertiaryContainer = Color(0xFF23405E)
    val OnTertiary = Color(0xFF16324F)
    val OnTertiaryContainer = Color(0xFFD4E4FB)

    val Background = Color(0xFF0C1113)
    val OnBackground = Color(0xFFE2E7E5)
    val SurfaceContainerLow = Color(0xFF12181A)
    val SurfaceContainer = Color(0xFF1A2123)
    val SurfaceContainerHigh = Color(0xFF232B2D)
    val OnSurface = Color(0xFFE2E7E5)
    val OnSurfaceVariant = Color(0xFFBFC9C6)
    val Outline = Color(0xFF889390)
    val OutlineVariant = Color(0xFF3D4745)

    val Error = Color(0xFFF2B8B5)
    val ErrorDim = Color(0xFFD99B98)
    val ErrorContainer = Color(0xFF5C1F1D)
    val OnError = Color(0xFF5F1412)
    val OnErrorContainer = Color(0xFFFFDAD7)

    /** Colores semánticos de estado (fuera de la paleta M3). */
    val StatusOk = Color(0xFF8FD6B0)
    val StatusWarning = Color(0xFFE8CB86)
    val StatusError = Color(0xFFF2B8B5)
}

/** Esquema de color oscuro de NEXO para Wear Material 3. */
val NexoDarkColorScheme: ColorScheme = ColorScheme(
    primary = NexoPalette.Primary,
    primaryDim = NexoPalette.PrimaryDim,
    primaryContainer = NexoPalette.PrimaryContainer,
    onPrimary = NexoPalette.OnPrimary,
    onPrimaryContainer = NexoPalette.OnPrimaryContainer,
    secondary = NexoPalette.Secondary,
    secondaryDim = NexoPalette.SecondaryDim,
    secondaryContainer = NexoPalette.SecondaryContainer,
    onSecondary = NexoPalette.OnSecondary,
    onSecondaryContainer = NexoPalette.OnSecondaryContainer,
    tertiary = NexoPalette.Tertiary,
    tertiaryDim = NexoPalette.TertiaryDim,
    tertiaryContainer = NexoPalette.TertiaryContainer,
    onTertiary = NexoPalette.OnTertiary,
    onTertiaryContainer = NexoPalette.OnTertiaryContainer,
    surfaceContainerLow = NexoPalette.SurfaceContainerLow,
    surfaceContainer = NexoPalette.SurfaceContainer,
    surfaceContainerHigh = NexoPalette.SurfaceContainerHigh,
    onSurface = NexoPalette.OnSurface,
    onSurfaceVariant = NexoPalette.OnSurfaceVariant,
    outline = NexoPalette.Outline,
    outlineVariant = NexoPalette.OutlineVariant,
    background = NexoPalette.Background,
    onBackground = NexoPalette.OnBackground,
    error = NexoPalette.Error,
    errorDim = NexoPalette.ErrorDim,
    errorContainer = NexoPalette.ErrorContainer,
    onError = NexoPalette.OnError,
    onErrorContainer = NexoPalette.OnErrorContainer,
)

/**
 * Tema de la aplicación. Tipografía, formas y esquema de movimiento se toman de Wear Material 3
 * por defecto; pueden sustituirse aquí sin tocar las pantallas.
 */
@Composable
fun NexoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NexoDarkColorScheme,
        content = content,
    )
}
