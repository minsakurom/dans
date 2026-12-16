package com.nexo.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/**
 * Paleta de NEXO: identidad morada sobre fondos oscuros.
 *
 * Diseñada para pantallas circulares AMOLED: negros con matiz violeta, superficies malva muy
 * oscuras y acentos lavanda. No se usa blanco puro en ningún texto ni fondo; el contraste se
 * consigue con lavanda claro sobre superficies oscuras.
 *
 * El tema es un punto de personalización aislado: cambiar estos valores (o sustituir [NexoTheme])
 * cambia toda la aplicación sin tocar las pantallas.
 */
object NexoPalette {
    // Acento principal (lavanda).
    val Primary = Color(0xFFCBA6FF)
    val PrimaryDim = Color(0xFFA98BE0)
    val PrimaryContainer = Color(0xFF3A2360)
    val OnPrimary = Color(0xFF2B1347)
    val OnPrimaryContainer = Color(0xFFEBDDFF)

    // Secundario (malva).
    val Secondary = Color(0xFFBFA8E0)
    val SecondaryDim = Color(0xFF9F89C4)
    val SecondaryContainer = Color(0xFF322647)
    val OnSecondary = Color(0xFF2A1B3F)
    val OnSecondaryContainer = Color(0xFFE9DFFB)

    // Terciario (violeta rosado).
    val Tertiary = Color(0xFFE6B8F2)
    val TertiaryDim = Color(0xFFC89BD6)
    val TertiaryContainer = Color(0xFF4A2856)
    val OnTertiary = Color(0xFF3A1547)
    val OnTertiaryContainer = Color(0xFFF7DBFF)

    // Fondos y superficies (negro con matiz violeta, sin grises claros).
    val Background = Color(0xFF0B0712)
    val OnBackground = Color(0xFFEDE4FF)
    val SurfaceContainerLow = Color(0xFF130D1E)
    val SurfaceContainer = Color(0xFF1A1228)
    val SurfaceContainerHigh = Color(0xFF251B38)
    val OnSurface = Color(0xFFEDE4FF)
    val OnSurfaceVariant = Color(0xFFC7B9E0)
    val Outline = Color(0xFF8F7DAF)
    val OutlineVariant = Color(0xFF3D2F56)

    // Errores (rosa apagado legible sobre morado oscuro).
    val Error = Color(0xFFFFB4C0)
    val ErrorDim = Color(0xFFE29AA8)
    val ErrorContainer = Color(0xFF5C1F33)
    val OnError = Color(0xFF3E0A1C)
    val OnErrorContainer = Color(0xFFFFD9E0)

    // Semánticos de estado (fuera de la paleta M3).
    val StatusOk = Color(0xFF9BE3C4)
    val StatusWarning = Color(0xFFF0CE8E)
    val StatusError = Color(0xFFFFB4C0)
}

/** Esquema de color oscuro morado de NEXO para Wear Material 3. */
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
