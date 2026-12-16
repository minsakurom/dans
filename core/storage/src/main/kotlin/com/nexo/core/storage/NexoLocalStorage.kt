package com.nexo.core.storage

import android.content.Context
import com.nexo.core.contracts.diagnostics.StorageStatusProvider
import com.nexo.core.contracts.module.ModuleEnablementStore
import com.nexo.core.contracts.module.ModuleScopedStorageFactory
import com.nexo.core.contracts.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope

/**
 * Fachada de la capa de almacenamiento local de NEXO.
 *
 * Agrupa las cuatro vistas de persistencia sobre un único DataStore y oculta el detalle de
 * DataStore a los módulos superiores (`:app` solo ve contratos). El archivo vive siempre en el
 * almacenamiento privado de la aplicación.
 */
class NexoLocalStorage(
    context: Context,
    scope: CoroutineScope,
) {
    private val dataFile = NexoDataStoreFiles.fileFor(context)
    private val dataStore = NexoDataStoreFactory.create(dataFile, scope)

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(dataStore)
    val moduleEnablementStore: ModuleEnablementStore = DataStoreModuleStateStore(dataStore)
    val moduleScopedStorageFactory: ModuleScopedStorageFactory =
        DataStoreModuleScopedStorageFactory(dataStore)
    val storageStatusProvider: StorageStatusProvider =
        DataStoreStorageStatusProvider(dataStore, dataFile)
}
