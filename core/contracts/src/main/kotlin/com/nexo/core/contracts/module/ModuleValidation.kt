package com.nexo.core.contracts.module

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion

enum class ModuleValidationError {
    INVALID_ID,
    NAME_BLANK,
    NAME_TOO_LONG,
    DESCRIPTION_BLANK,
    DESCRIPTION_TOO_LONG,
    AUTHOR_BLANK,
    AUTHOR_TOO_LONG,
    TOO_MANY_CAPABILITIES,
    INVALID_CAPABILITY_ID,
    CAPABILITY_DESCRIPTION_BLANK,
    API_MAJOR_MISMATCH,
    API_MINOR_TOO_NEW,
    CORE_VERSION_TOO_LOW,
}

sealed interface ModuleValidationResult {
    data object Valid : ModuleValidationResult

    data class Invalid(val errors: List<ModuleValidationError>) : ModuleValidationResult {
        init {
            require(errors.isNotEmpty()) { "Invalid requiere al menos un error" }
        }
    }
}

/**
 * Validación pura de descriptores de módulo. Se aplica en el registro antes de aceptar un módulo,
 * de modo que un descriptor defectuoso nunca llegue al gestor de módulos.
 */
object ModuleDescriptorValidator {
    const val MAX_ID_LENGTH: Int = 64
    const val MAX_NAME_LENGTH: Int = 60
    const val MAX_DESCRIPTION_LENGTH: Int = 400
    const val MAX_AUTHOR_LENGTH: Int = 60
    const val MAX_CAPABILITIES: Int = 16

    private val ID_PATTERN = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*$")
    private val CAPABILITY_ID_PATTERN = Regex("^[a-z][a-z0-9_]*$")

    fun isValidId(id: String): Boolean =
        id.length in 3..MAX_ID_LENGTH && ID_PATTERN.matches(id)

    fun validate(
        descriptor: ModuleDescriptor,
        hostApiVersion: ModuleApiVersion = NexoCore.MODULE_API_VERSION,
        hostCoreVersion: SemanticVersion = NexoCore.VERSION,
    ): ModuleValidationResult {
        val errors = mutableListOf<ModuleValidationError>()

        if (!isValidId(descriptor.id)) errors += ModuleValidationError.INVALID_ID
        if (descriptor.name.isBlank()) errors += ModuleValidationError.NAME_BLANK
        if (descriptor.name.length > MAX_NAME_LENGTH) errors += ModuleValidationError.NAME_TOO_LONG
        if (descriptor.description.isBlank()) errors += ModuleValidationError.DESCRIPTION_BLANK
        if (descriptor.description.length > MAX_DESCRIPTION_LENGTH) {
            errors += ModuleValidationError.DESCRIPTION_TOO_LONG
        }
        if (descriptor.author.isBlank()) errors += ModuleValidationError.AUTHOR_BLANK
        if (descriptor.author.length > MAX_AUTHOR_LENGTH) errors += ModuleValidationError.AUTHOR_TOO_LONG

        if (descriptor.capabilities.size > MAX_CAPABILITIES) {
            errors += ModuleValidationError.TOO_MANY_CAPABILITIES
        }
        descriptor.capabilities.forEach { capability ->
            if (!CAPABILITY_ID_PATTERN.matches(capability.id)) {
                errors += ModuleValidationError.INVALID_CAPABILITY_ID
            }
            if (capability.description.isBlank()) {
                errors += ModuleValidationError.CAPABILITY_DESCRIPTION_BLANK
            }
        }

        val required = descriptor.apiVersion
        if (required.major != hostApiVersion.major) {
            errors += ModuleValidationError.API_MAJOR_MISMATCH
        } else if (required.minor > hostApiVersion.minor) {
            errors += ModuleValidationError.API_MINOR_TOO_NEW
        }

        val minCore = descriptor.minCoreVersion
        if (minCore != null && minCore > hostCoreVersion) {
            errors += ModuleValidationError.CORE_VERSION_TOO_LOW
        }

        return if (errors.isEmpty()) {
            ModuleValidationResult.Valid
        } else {
            ModuleValidationResult.Invalid(errors.distinct())
        }
    }
}
