package com.nexo.core.contracts.module

import com.nexo.core.contracts.version.SemanticVersion
import kotlinx.coroutines.flow.StateFlow

/** Entrada completa que el registro necesita para poder instanciar un módulo. */
data class ModuleEntry(
    val descriptor: ModuleDescriptor,
    val factory: ModuleFactory,
    val origin: ModuleOrigin = ModuleOrigin.BUILT_IN,
)

/** Vista pública de un módulo registrado (sin fábrica ni detalles internos). */
data class RegisteredModule(
    val descriptor: ModuleDescriptor,
    val origin: ModuleOrigin,
)

data class ModuleRegistrySnapshot(
    val modules: List<RegisteredModule> = emptyList(),
) {
    val count: Int get() = modules.size
}

sealed interface ModuleRegistrationResult {
    data object Registered : ModuleRegistrationResult

    data object DuplicateId : ModuleRegistrationResult

    data class Rejected(val errors: List<ModuleValidationError>) : ModuleRegistrationResult
}

/**
 * Registro de módulos de NEXO: única puerta de entrada para dar de alta un módulo.
 *
 * El registro valida el descriptor y la compatibilidad de API; no ejecuta código de módulos ni
 * gestiona su ciclo de vida (eso corresponde a [ModuleManager]). Un identificador duplicado nunca
 * sobrescribe al módulo existente.
 */
interface ModuleRegistry {
    val snapshot: StateFlow<ModuleRegistrySnapshot>

    fun register(entry: ModuleEntry): ModuleRegistrationResult

    /** Elimina un módulo del registro. Devuelve `true` si existía. */
    fun unregister(moduleId: String): Boolean

    /** Devuelve la entrada registrada (incluida su fábrica) o `null`. Uso interno del núcleo. */
    fun entry(moduleId: String): ModuleEntry?
}

/** Entrada del catálogo de módulos disponibles (aún no instalados). */
data class AvailableModule(
    val id: String,
    val name: String,
    val description: String,
    val latestVersion: SemanticVersion,
    val origin: ModuleOrigin = ModuleOrigin.CATALOG,
)

/**
 * Fuente de módulos disponibles para instalar. En v1 existe una implementación vacía; el catálogo
 * remoto se incorporará en una fase posterior.
 */
interface ModuleCatalog {
    val modules: StateFlow<List<AvailableModule>>
}
