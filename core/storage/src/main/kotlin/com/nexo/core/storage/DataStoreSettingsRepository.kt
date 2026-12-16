package com.nexo.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.nexo.core.contracts.settings.NexoSettings
import com.nexo.core.contracts.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Preferencias básicas de NEXO persistidas en DataStore.
 *
 * - Lectura: si el archivo está corrupto o no se puede leer ([IOException]), se usan los valores
 *   por defecto en lugar de propagar el fallo a la interfaz.
 * - Escritura: `edit` es atómico y seguro entre corrutinas.
 */
class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<NexoSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences.toNexoSettings() }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[StorageKeys.HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        dataStore.edit { it[StorageKeys.AUTO_UPDATE_CHECK_ENABLED] = enabled }
    }

    override suspend fun setDiagnosticsLoggingEnabled(enabled: Boolean) {
        dataStore.edit { it[StorageKeys.DIAGNOSTICS_LOGGING_ENABLED] = enabled }
    }
}

internal fun Preferences.toNexoSettings(): NexoSettings {
    val defaults = NexoSettings()
    return NexoSettings(
        hapticsEnabled = this[StorageKeys.HAPTICS_ENABLED] ?: defaults.hapticsEnabled,
        autoUpdateCheckEnabled = this[StorageKeys.AUTO_UPDATE_CHECK_ENABLED] ?: defaults.autoUpdateCheckEnabled,
        diagnosticsLoggingEnabled = this[StorageKeys.DIAGNOSTICS_LOGGING_ENABLED] ?: defaults.diagnosticsLoggingEnabled,
    )
}
