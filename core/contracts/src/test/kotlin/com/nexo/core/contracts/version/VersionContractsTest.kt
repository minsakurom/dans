package com.nexo.core.contracts.version

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionContractsTest {

    @Test
    fun `semantic version parsea y compara correctamente`() {
        val v = SemanticVersion.parse("1.2.3")
        assertEquals(SemanticVersion(1, 2, 3), v)
        assertEquals("1.2.3", v.toString())

        assertTrue(SemanticVersion(1, 2, 4) > v)
        assertTrue(SemanticVersion(2, 0, 0) > SemanticVersion(1, 9, 9))
        assertFalse(SemanticVersion(1, 2, 3) > v)
    }

    @Test
    fun `semantic version rechaza formatos invalidos`() {
        assertNull(SemanticVersion.parseOrNull("1.2"))
        assertNull(SemanticVersion.parseOrNull("1.2.3-beta"))
        assertNull(SemanticVersion.parseOrNull("v1.2.3"))
        assertNull(SemanticVersion.parseOrNull("1..3"))
        assertNull(SemanticVersion.parseOrNull(""))
        assertNull(SemanticVersion.parseOrNull("1.2.999999"))
    }

    @Test
    fun `api de modulos acepta misma mayor con menor igual o inferior`() {
        val host = ModuleApiVersion(1, 2)
        assertTrue(host.supports(ModuleApiVersion(1, 0)))
        assertTrue(host.supports(ModuleApiVersion(1, 2)))
        assertFalse(host.supports(ModuleApiVersion(1, 3)))
        assertFalse(host.supports(ModuleApiVersion(2, 0)))
        assertFalse(ModuleApiVersion(1, 0).supports(ModuleApiVersion(1, 1)))
    }

    @Test
    fun `api de modulos parsea textos validos`() {
        assertEquals(ModuleApiVersion(1, 0), ModuleApiVersion.parse("1.0"))
        assertNull(ModuleApiVersion.parseOrNull("0.9"))
        assertNull(ModuleApiVersion.parseOrNull("1"))
        assertNull(ModuleApiVersion.parseOrNull("abc"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `api de modulos rechaza mayor menor que uno`() {
        ModuleApiVersion(0, 1)
    }
}
