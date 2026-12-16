package com.nexo.core.contracts.module

import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion

/**
 * Capacidad declarada por un módulo. El núcleo no interpreta capacidades en v1; sirven para
 * informar al usuario y para una futura negociación de permisos.
 */
data class ModuleCapability(
    val id: String,
    val description: String,
)

/**
 * Metadatos inmutables que describen un módulo ante el núcleo.
 *
 * @property id identificador estable y único (minúsculas, dígitos, `_` y `.`).
 * @property apiVersion versión mínima del contrato de módulos que el módulo necesita.
 * @property enabledByDefault estado inicial si el usuario no ha guardado una decisión.
 * @property minCoreVersion versión mínima del núcleo; `null` significa sin requisito adicional.
 */
data class ModuleDescriptor(
    val id: String,
    val name: String,
    val version: SemanticVersion,
    val description: String,
    val author: String,
    val apiVersion: ModuleApiVersion = ModuleApiVersion.CURRENT,
    val capabilities: Set<ModuleCapability> = emptySet(),
    val enabledByDefault: Boolean = false,
    val minCoreVersion: SemanticVersion? = null,
)

/** Procedencia de un módulo. En v1 solo se admiten módulos compilados con la aplicación. */
enum class ModuleOrigin {
    /** Incluido internamente en el binario de NEXO. */
    BUILT_IN,

    /** Empaquetado con la aplicación en una futura fase. */
    BUNDLED,

    /** Obtenido de un catálogo firmado en una futura fase (nunca código arbitrario sin verificar). */
    CATALOG,
}
