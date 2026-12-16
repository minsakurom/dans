package com.nexo.core.kernel

import com.nexo.core.contracts.time.TimeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryErrorLogTest {

    private var now = 1_000L
    private val clock = TimeProvider { now++ }

    @Test
    fun `errores recientes aparecen primero con marca de tiempo`() {
        val log = InMemoryErrorLog(timeProvider = clock)
        log.report("ModuleManager", "E1", "Primero")
        log.report("Storage", "E2", "Segundo")

        assertEquals(2, log.errors.value.size)
        assertEquals("E2", log.errors.value.first().code)
        assertEquals(1_001L, log.errors.value.first().timestampEpochMillis)
        assertEquals("Primero", log.errors.value.last().message)
    }

    @Test
    fun `capacidad maxima descarta los errores mas antiguos`() {
        val log = InMemoryErrorLog(timeProvider = clock, capacity = 3)
        repeat(5) { index -> log.report("src", "E$index", "Error $index") }

        assertEquals(3, log.errors.value.size)
        assertEquals(listOf("E4", "E3", "E2"), log.errors.value.map { it.code })
    }

    @Test
    fun `sanea saltos de linea, trunca y aplica valores por defecto`() {
        val longMessage = "línea1\nlínea2\t" + "x".repeat(500)
        val log = InMemoryErrorLog(timeProvider = clock)
        log.report("  ", "  ", longMessage)
        log.report("\n\n", "CODE\nX", "   ")

        val first = log.errors.value.last()
        assertEquals("desconocido", first.source)
        assertEquals("ERROR", first.code)
        assertTrue(first.message.startsWith("línea1 línea2 x"))
        assertEquals(InMemoryErrorLog.MAX_MESSAGE_LENGTH, first.message.length)
        assertTrue(!first.message.contains("\n"))

        val second = log.errors.value.first()
        assertEquals("CODE X", second.code)
        assertEquals("Error sin detalle", second.message)
    }

    @Test
    fun `si el registro esta desactivado no almacena errores nuevos`() {
        var enabled = true
        val log = InMemoryErrorLog(timeProvider = clock, recordingEnabled = { enabled })
        log.report("src", "A", "Guardado")
        enabled = false
        log.report("src", "B", "Descartado")

        assertEquals(listOf("A"), log.errors.value.map { it.code })
    }

    @Test
    fun `clear vacia el registro`() {
        val log = InMemoryErrorLog(timeProvider = clock)
        log.report("src", "A", "Mensaje")
        log.clear()
        assertTrue(log.errors.value.isEmpty())
    }
}
