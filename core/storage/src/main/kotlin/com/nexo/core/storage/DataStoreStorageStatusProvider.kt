package com.nexo.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.StorageStatus
import com.nexo.core.contracts.diagnostics.StorageStatusProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.IOException

/**
 * Calcula el estado del almacenamiento local bajo demanda: si el archivo existe, su tamaño, si
 * es legible y cuántas decisiones de módulos hay persistidas.
 *
 * La lectura del archivo se hace siempre en un contexto suspendido (nunca en el hilo principal).
 */
class DataStoreStorageStatusProvider(
    private val dataStore: DataStore<Preferences>,
    private val dataFile: File,
) : StorageStatusProvider {

    private val _status = MutableStateFlow(initialStatus())
    override val status: StateFlow<StorageStatus> = _status.asStateFlow()

    override suspend fun refresh() {
        _status.value = try {
            val preferences = dataStore.data
                .catch { error ->
                    if (error is IOException) emit(emptyPreferences()) else throw error
                }
                .first()
            val decisionCount = preferences.asMap().keys.count { key ->
                key.name.startsWith(StorageKeys.MODULE_STATE_PREFIX) &&
                    preferences[key] != null
            }
            StorageStatus(
                readable = true,
                dataFilePresent = dataFile.exists(),
                dataFileBytes = if (dataFile.exists()) dataFile.length() else 0L,
                persistedDecisionCount = decisionCount,
                schemaVersion = preferences[StorageKeys.SCHEMA_VERSION] ?: NexoCore.STORAGE_SCHEMA_VERSION,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StorageStatus(
                readable = false,
                dataFilePresent = dataFile.exists(),
                dataFileBytes = if (dataFile.exists()) dataFile.length() else 0L,
                persistedDecisionCount = _status.value.persistedDecisionCount,
                schemaVersion = _status.value.schemaVersion,
            )
        }
    }

    private fun initialStatus(): StorageStatus = StorageStatus(
        readable = true,
        dataFilePresent = dataFile.exists(),
        dataFileBytes = if (dataFile.exists()) dataFile.length() else 0L,
        persistedDecisionCount = 0,
        schemaVersion = NexoCore.STORAGE_SCHEMA_VERSION,
    )
}
