package com.nexo.core.kernel

import com.nexo.core.contracts.diagnostics.ErrorRecord
import com.nexo.core.contracts.module.ModuleRegistrationResult
import com.nexo.core.contracts.module.ModuleValidationError
import com.nexo.core.contracts.version.ModuleApiVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultModuleRegistryTest {

    @Test
    fun `registro vacio al crearse`() {
        val registry = DefaultModuleRegistry()
        assertEquals(0, registry.snapshot.value.count)
        assertTrue(registry.snapshot.value.modules.isEmpty())
    }

    @Test
    fun `registrar modulo valido actualiza snapshot y conserva la entrada`() {
        val registry = DefaultModuleRegistry()
        val moduleEntry = entry(descriptor(id = "nexo.alpha", name = "Alpha"))

        assertEquals(ModuleRegistrationResult.Registered, registry.register(moduleEntry))
        assertEquals(1, registry.snapshot.value.count)
        assertEquals("nexo.alpha", registry.snapshot.value.modules.single().descriptor.id)
        assertEquals(moduleEntry, registry.entry("nexo.alpha"))
    }

    @Test
    fun `identificador duplicado no reemplaza al modulo existente`() {
        val registry = DefaultModuleRegistry()
        val original = entry(descriptor(id = "nexo.dup", name = "Original"))
        val duplicate = entry(descriptor(id = "nexo.dup", name = "Duplicado"))
        registry.register(original)

        assertEquals(ModuleRegistrationResult.DuplicateId, registry.register(duplicate))
        assertEquals(1, registry.snapshot.value.count)
        assertEquals("Original", registry.snapshot.value.modules.single().descriptor.name)
        assertEquals(original, registry.entry("nexo.dup"))
    }

    @Test
    fun `descriptor invalido se rechaza y se informa al diagnostico`() {
        val reported = mutableListOf<ErrorRecord>()
        val registry = DefaultModuleRegistry { source, code, message ->
            reported += ErrorRecord(0L, source, code, message)
        }

        val result = registry.register(entry(descriptor(id = "ID-INVALIDO", name = " ")))

        assertTrue(result is ModuleRegistrationResult.Rejected)
        assertTrue((result as ModuleRegistrationResult.Rejected).errors.contains(ModuleValidationError.INVALID_ID))
        assertEquals(0, registry.snapshot.value.count)
        assertEquals(1, reported.size)
        assertEquals("MODULE_REJECTED", reported.single().code)
    }

    @Test
    fun `api de modulos incompatible es rechazada`() {
        val registry = DefaultModuleRegistry()
        val result = registry.register(
            entry(descriptor(id = "nexo.future", apiVersion = ModuleApiVersion(2, 0))),
        )
        assertTrue(result is ModuleRegistrationResult.Rejected)
        assertEquals(0, registry.snapshot.value.count)
    }

    @Test
    fun `desregistrar elimina el modulo del snapshot`() {
        val registry = DefaultModuleRegistry()
        registry.register(entry(descriptor(id = "nexo.alpha")))
        registry.register(entry(descriptor(id = "nexo.beta", name = "Beta")))

        assertTrue(registry.unregister("nexo.alpha"))
        assertFalse(registry.unregister("nexo.alpha"))
        assertEquals(listOf("nexo.beta"), registry.snapshot.value.modules.map { it.descriptor.id })
        assertNull(registry.entry("nexo.alpha"))
    }
}
