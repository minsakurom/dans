package com.nexo.wearable

import com.nexo.core.communication.CommunicationProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearablePathsTest {

    @Test
    fun `las rutas del contrato se prefijan con nexo`() {
        assertEquals("/nexo/sync.state", WearablePaths.toWireOrNull("sync.state"))
        assertEquals("/nexo/modules.catalog", WearablePaths.toWireOrNull("modules.catalog"))
        assertEquals("/nexo/a_b.c2", WearablePaths.toWireOrNull("a_b.c2"))
    }

    @Test
    fun `el prefijo se elimina al recibir`() {
        assertEquals("sync.state", WearablePaths.fromWireOrNull("/nexo/sync.state"))
        assertEquals("a_b.c", WearablePaths.fromWireOrNull("/nexo/a_b.c"))
    }

    @Test
    fun `las rutas validas sobreviven el mapeo ida y vuelta`() {
        listOf("sync.state", "modules.catalog", "a1.b2_c.d3", "x").forEach { path ->
            val wire = WearablePaths.toWireOrNull(path)
            assertEquals(path, WearablePaths.fromWireOrNull(wire!!))
        }
    }

    @Test
    fun `rutas ajenas o malformadas se rechazan`() {
        val rejected = listOf(
            "/other/path",
            "/nexo/",
            "/nexo/NOT_VALID",
            "/nexo/sync..state",
            "/nexo/Sync.state",
            "/nexo/sync/state",
            "/nexo/sync.state/extra",
            "/nexo//doble",
            "sync.state",
            "",
        )
        rejected.forEach { wire ->
            assertNull("'$wire' debería rechazarse", WearablePaths.fromWireOrNull(wire))
        }
    }

    @Test
    fun `una ruta sobre el limite del contrato se rechaza en ambos sentidos`() {
        val tooLong = "a".repeat(CommunicationProtocol.MAX_PATH_LENGTH + 1)
        val atLimit = "a".repeat(CommunicationProtocol.MAX_PATH_LENGTH)

        assertNull(WearablePaths.toWireOrNull(tooLong))
        assertEquals("/nexo/$atLimit", WearablePaths.toWireOrNull(atLimit))
        assertNull(WearablePaths.fromWireOrNull(WearablePaths.PREFIX + tooLong))
        assertEquals(atLimit, WearablePaths.fromWireOrNull(WearablePaths.PREFIX + atLimit))
    }

    @Test
    fun `el prefijo de nexo es unico y coincide con el manifiesto`() {
        assertEquals("/nexo/", WearablePaths.PREFIX)
        assertTrue(WearablePaths.isValidContractPath("sync.state"))
    }
}
