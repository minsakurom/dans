package com.nexo.core.contracts.core

import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion

/**
 * Constantes e identidad del núcleo de NEXO.
 *
 * La versión del núcleo es independiente de la versión de la aplicación Android: permite que la
 * plataforma evolucione sin romper los contratos de módulos.
 */
object NexoCore {
    const val NAME: String = "NEXO"

    /** Versión del núcleo incluida en esta entrega. */
    val VERSION: SemanticVersion = SemanticVersion(major = 1, minor = 0, patch = 0)

    /** Contrato de módulos que implementa esta versión del núcleo. */
    val MODULE_API_VERSION: ModuleApiVersion = ModuleApiVersion(major = 1, minor = 0)

    /** Versión del esquema de almacenamiento local. */
    const val STORAGE_SCHEMA_VERSION: Int = 1
}
