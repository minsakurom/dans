package com.nexo.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import okio.FileSystem
import okio.Path.Companion.toPath
import java.io.File

/**
 * Localización y creación del único archivo DataStore de NEXO.
 *
 * Toda la persistencia local (preferencias, decisiones de módulos y datos aislados por módulo)
 * vive en `files/datastore/nexo.preferences_pb`, dentro del almacenamiento privado de la app.
 */
object NexoDataStoreFiles {
    const val DIRECTORY_NAME: String = "datastore"
    const val FILE_NAME: String = "nexo.preferences_pb"

    fun fileFor(context: Context): File =
        File(File(context.applicationContext.filesDir, DIRECTORY_NAME), FILE_NAME)
}

object NexoDataStoreFactory {
    /**
     * Crea el DataStore sobre `file`.
     *
     * Se usa la variante basada en okio porque su escritura atómica funciona de forma consistente
     * en Android y en la JVM de escritorio (Windows), lo que permite ejecutar las pruebas de
     * persistencia reales en el equipo de desarrollo. En Android el resultado es equivalente.
     */
    fun create(file: File, scope: CoroutineScope): DataStore<Preferences> {
        file.parentFile?.mkdirs()
        val storage = OkioStorage(
            fileSystem = FileSystem.SYSTEM,
            serializer = PreferencesSerializer,
            producePath = { file.absolutePath.toPath() },
        )
        return PreferenceDataStoreFactory.create(storage = storage, scope = scope)
    }
}

/** Claves internas del DataStore. Ninguna contiene datos sensibles. */
internal object StorageKeys {
    val HAPTICS_ENABLED = booleanPreferencesKey("settings_haptics_enabled")
    val AUTO_UPDATE_CHECK_ENABLED = booleanPreferencesKey("settings_auto_update_check_enabled")
    val DIAGNOSTICS_LOGGING_ENABLED = booleanPreferencesKey("settings_diagnostics_logging_enabled")
    val SCHEMA_VERSION = intPreferencesKey("schema_version")

    const val MODULE_STATE_PREFIX: String = "module_state_"
    const val MODULE_DATA_PREFIX: String = "module_data_"
    const val MODULE_STATE_ENABLED: String = "enabled"
    const val MODULE_STATE_DISABLED: String = "disabled"

    fun moduleStateKey(moduleId: String) = stringPreferencesKey(MODULE_STATE_PREFIX + moduleId)

    fun moduleDataPrefix(moduleId: String): String = MODULE_DATA_PREFIX + moduleId + "."

    fun moduleDataKey(moduleId: String, key: String) = stringPreferencesKey(moduleDataPrefix(moduleId) + key)
}
