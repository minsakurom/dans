package com.nexo.core.contracts.module

import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import kotlinx.coroutines.flow.Flow

/**
 * ciclo de vida implementado por todo módulo de NEXO.
 *
 * Contrato (API de módulos 1.0):
 * - El núcleo crea una instancia nueva mediante [ModuleFactory] y llama a [onCreate].
 * - Si el módulo está habilitado, llama a [onEnable] inmediatamente después.
 * - Al deshabilitarlo, llama a [onDisable] y después a [onDestroy]; la instancia se descarta.
 * - Cualquier excepción en el ciclo de vida es aislada por el núcleo: el módulo pasa a estado
 *   `FAILED` y el resto de NEXO sigue funcionando.
 * - El módulo nunca recibe el `Context` de Android ni acceso directo al núcleo: solo [ModuleContext].
 */
interface NexoModule {
    suspend fun onCreate(context: ModuleContext) {}

    suspend fun onEnable(context: ModuleContext) {}

    suspend fun onDisable(context: ModuleContext) {}

    suspend fun onDestroy() {}
}

/** Fábrica que crea una instancia nueva del módulo. */
fun interface ModuleFactory {
    fun create(): NexoModule
}

/**
 * Acceso acotado que el núcleo entrega a un módulo. Las implementaciones futuras podrán añadir
 * capacidades (eventos, servicios) manteniendo compatibilidad dentro de la misma versión MAYOR.
 */
interface ModuleContext {
    val moduleId: String
    val hostVersion: SemanticVersion
    val moduleApiVersion: ModuleApiVersion
    val storage: ModuleScopedStorage
    val logger: ModuleLogger
}

/**
 * Almacenamiento aislado por módulo. Las claves son locales al módulo; el núcleo las prefija para
 * que dos módulos nunca compartan datos.
 */
interface ModuleScopedStorage {
    suspend fun getString(key: String): String?

    suspend fun putString(key: String, value: String)

    suspend fun remove(key: String)

    /** Observa los valores del módulo. Mapa clave -> valor. */
    fun observe(): Flow<Map<String, String>>
}

fun interface ModuleScopedStorageFactory {
    fun forModule(moduleId: String): ModuleScopedStorage
}

/**
 * Registro de eventos del módulo. El núcleo decide cómo materializarlo (en v1: registro de
 * diagnóstico en memoria, sin datos sensibles).
 */
interface ModuleLogger {
    fun info(message: String)

    fun warn(message: String)

    fun error(message: String)
}
