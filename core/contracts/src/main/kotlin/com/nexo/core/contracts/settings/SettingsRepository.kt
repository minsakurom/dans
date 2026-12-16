package com.nexo.core.contracts.settings

import kotlinx.coroutines.flow.Flow

/**
 * Preferencias básicas de NEXO. Los valores por defecto son conservadores y permiten usar la
 * aplicación sin conexión ni configuración previa.
 */
data class NexoSettings(
    val hapticsEnabled: Boolean = true,
    /** Preferencia preparada para el futuro sistema de actualizaciones; en v1 no dispara nada. */
    val autoUpdateCheckEnabled: Boolean = false,
    /** Si está desactivado, el registro de diagnóstico deja de almacenar errores nuevos. */
    val diagnosticsLoggingEnabled: Boolean = true,
)

interface SettingsRepository {
    val settings: Flow<NexoSettings>

    suspend fun setHapticsEnabled(enabled: Boolean)

    suspend fun setAutoUpdateCheckEnabled(enabled: Boolean)

    suspend fun setDiagnosticsLoggingEnabled(enabled: Boolean)
}
