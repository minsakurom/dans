package com.nexo.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.nexo.core.contracts.module.ModuleDescriptorValidator
import com.nexo.core.contracts.module.ModuleEnablement
import com.nexo.core.contracts.module.ModuleEnablementStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Persistencia de las decisiones de activación de módulos.
 *
 * Cada módulo guarda una única clave `module_state_<id>` con valor `enabled` o `disabled`.
 * Las decisiones del usuario siempre prevalecen sobre `enabledByDefault`.
 */
class DataStoreModuleStateStore(
    private val dataStore: DataStore<Preferences>,
) : ModuleEnablementStore {

    override val enablement: Flow<ModuleEnablement> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences.toModuleEnablement() }

    override suspend fun setDecision(moduleId: String, enabled: Boolean) {
        require(ModuleDescriptorValidator.isValidId(moduleId)) {
            "Identificador de módulo no válido: '$moduleId'"
        }
        dataStore.edit { preferences ->
            preferences[StorageKeys.moduleStateKey(moduleId)] =
                if (enabled) StorageKeys.MODULE_STATE_ENABLED else StorageKeys.MODULE_STATE_DISABLED
        }
    }
}

internal fun Preferences.toModuleEnablement(): ModuleEnablement {
    val enabled = LinkedHashSet<String>()
    val disabled = LinkedHashSet<String>()
    asMap().forEach { (key, value) ->
        val name = key.name
        if (!name.startsWith(StorageKeys.MODULE_STATE_PREFIX)) return@forEach
        val moduleId = name.removePrefix(StorageKeys.MODULE_STATE_PREFIX)
        if (!ModuleDescriptorValidator.isValidId(moduleId)) return@forEach
        when (value) {
            StorageKeys.MODULE_STATE_ENABLED -> enabled += moduleId
            StorageKeys.MODULE_STATE_DISABLED -> disabled += moduleId
        }
    }
    return ModuleEnablement(
        explicitlyEnabledIds = enabled,
        explicitlyDisabledIds = disabled,
    )
}
