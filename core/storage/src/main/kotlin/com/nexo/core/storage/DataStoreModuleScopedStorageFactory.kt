package com.nexo.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.nexo.core.contracts.module.ModuleDescriptorValidator
import com.nexo.core.contracts.module.ModuleScopedStorage
import com.nexo.core.contracts.module.ModuleScopedStorageFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Almacenamiento aislado por módulo sobre el mismo DataStore de NEXO.
 *
 * Las claves se prefijan con `module_data_<moduleId>.`, de modo que un módulo no puede leer ni
 * sobrescribir datos de otro. Las claves de módulo se validan antes de usarse.
 */
class DataStoreModuleScopedStorageFactory(
    private val dataStore: DataStore<Preferences>,
) : ModuleScopedStorageFactory {

    override fun forModule(moduleId: String): ModuleScopedStorage {
        require(ModuleDescriptorValidator.isValidId(moduleId)) {
            "Identificador de módulo no válido: '$moduleId'"
        }
        return DataStoreModuleScopedStorage(dataStore, moduleId)
    }
}

private class DataStoreModuleScopedStorage(
    private val dataStore: DataStore<Preferences>,
    private val moduleId: String,
) : ModuleScopedStorage {

    private val dataPrefix = StorageKeys.moduleDataPrefix(moduleId)

    override suspend fun getString(key: String): String? {
        validateKey(key)
        return dataStore.data
            .catch { error ->
                if (error is IOException) emit(emptyPreferences()) else throw error
            }
            .map { it[StorageKeys.moduleDataKey(moduleId, key)] }
            .first()
    }

    override suspend fun putString(key: String, value: String) {
        validateKey(key)
        require(value.length <= MAX_VALUE_LENGTH) {
            "El valor supera el máximo permitido ($MAX_VALUE_LENGTH caracteres)"
        }
        dataStore.edit { it[StorageKeys.moduleDataKey(moduleId, key)] = value }
    }

    override suspend fun remove(key: String) {
        validateKey(key)
        dataStore.edit { it.remove(StorageKeys.moduleDataKey(moduleId, key)) }
    }

    override fun observe(): Flow<Map<String, String>> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            buildMap {
                preferences.asMap().forEach { (prefKey, value) ->
                    val name = prefKey.name
                    if (name.startsWith(dataPrefix) && value is String) {
                        put(name.removePrefix(dataPrefix), value)
                    }
                }
            }
        }

    private fun validateKey(key: String) {
        require(KEY_PATTERN.matches(key)) {
            "Clave de módulo no válida: '$key' (1..$MAX_KEY_LENGTH caracteres alfanuméricos, '_', '-' o '.')"
        }
    }

    private companion object {
        const val MAX_KEY_LENGTH = 64
        const val MAX_VALUE_LENGTH = 8_192
        val KEY_PATTERN = Regex("^[A-Za-z0-9_.-]{1,$MAX_KEY_LENGTH}$")
    }
}
