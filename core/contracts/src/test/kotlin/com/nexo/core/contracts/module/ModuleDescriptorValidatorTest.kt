package com.nexo.core.contracts.module

import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleDescriptorValidatorTest {

    private fun descriptor(
        id: String = "nexo.demo",
        name: String = "Demo",
        description: String = "Módulo de ejemplo",
        author: String = "NEXO",
        apiVersion: ModuleApiVersion = ModuleApiVersion(1, 0),
        capabilities: Set<ModuleCapability> = setOf(ModuleCapability("demo_basic", "Prueba")),
        minCoreVersion: SemanticVersion? = null,
    ) = ModuleDescriptor(
        id = id,
        name = name,
        version = SemanticVersion(1, 0, 0),
        description = description,
        author = author,
        apiVersion = apiVersion,
        capabilities = capabilities,
        minCoreVersion = minCoreVersion,
    )

    @Test
    fun `descriptor valido pasa la validacion`() {
        assertEquals(ModuleValidationResult.Valid, ModuleDescriptorValidator.validate(descriptor()))
    }

    @Test
    fun `ids invalidos son rechazados`() {
        listOf("", "ab", "Demo", "1demo", "demo!", "demo..x", "demo.", "demo space").forEach { id ->
            val result = ModuleDescriptorValidator.validate(descriptor(id = id))
            assertTrue("id '$id' debería ser inválido", result is ModuleValidationResult.Invalid)
            assertTrue((result as ModuleValidationResult.Invalid).errors.contains(ModuleValidationError.INVALID_ID))
        }
    }

    @Test
    fun `campos en blanco o demasiado largos son rechazados`() {
        val result = ModuleDescriptorValidator.validate(
            descriptor(
                name = " ",
                description = "",
                author = "x".repeat(ModuleDescriptorValidator.MAX_AUTHOR_LENGTH + 1),
            ),
        ) as ModuleValidationResult.Invalid

        assertTrue(result.errors.containsAll(listOf(
            ModuleValidationError.NAME_BLANK,
            ModuleValidationError.DESCRIPTION_BLANK,
            ModuleValidationError.AUTHOR_TOO_LONG,
        )))
    }

    @Test
    fun `demasiadas capacidades o con id invalido son rechazadas`() {
        val caps = (1..ModuleDescriptorValidator.MAX_CAPABILITIES + 1)
            .map { ModuleCapability("cap_$it", "desc") }
            .toSet() + ModuleCapability("CAP-INVALIDA", " ")
        val result = ModuleDescriptorValidator.validate(descriptor(capabilities = caps)) as ModuleValidationResult.Invalid

        assertTrue(result.errors.contains(ModuleValidationError.TOO_MANY_CAPABILITIES))
        assertTrue(result.errors.contains(ModuleValidationError.INVALID_CAPABILITY_ID))
        assertTrue(result.errors.contains(ModuleValidationError.CAPABILITY_DESCRIPTION_BLANK))
    }

    @Test
    fun `incompatibilidad de api de modulos es detectada`() {
        val major = ModuleDescriptorValidator.validate(descriptor(apiVersion = ModuleApiVersion(2, 0)))
        assertTrue((major as ModuleValidationResult.Invalid).errors.contains(ModuleValidationError.API_MAJOR_MISMATCH))

        val minor = ModuleDescriptorValidator.validate(
            descriptor(apiVersion = ModuleApiVersion(1, 5)),
            hostApiVersion = ModuleApiVersion(1, 2),
        ) as ModuleValidationResult.Invalid
        assertTrue(minor.errors.contains(ModuleValidationError.API_MINOR_TOO_NEW))
    }

    @Test
    fun `version minima del nucleo superior es rechazada`() {
        val result = ModuleDescriptorValidator.validate(
            descriptor(minCoreVersion = SemanticVersion(2, 0, 0)),
            hostCoreVersion = SemanticVersion(1, 0, 0),
        ) as ModuleValidationResult.Invalid
        assertTrue(result.errors.contains(ModuleValidationError.CORE_VERSION_TOO_LOW))
    }
}
