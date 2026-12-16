package com.nexo.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoNavigationTest {

    @Test
    fun `la portada es la pantalla de modulos`() {
        assertEquals(NexoDestination.MODULES, NexoDestination.START)
        assertEquals("modules", NexoDestination.START.route)
    }

    @Test
    fun `las rutas son unicas y no vacias`() {
        val routes = NexoDestination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
        assertTrue(routes.all { it.isNotBlank() })
    }

    @Test
    fun `fromRoute resuelve destinos conocidos y rechaza desconocidos`() {
        NexoDestination.entries.forEach { destination ->
            assertEquals(destination, NexoDestination.fromRoute(destination.route))
        }
        assertNull(NexoDestination.fromRoute("home"))
        assertNull(NexoDestination.fromRoute(""))
        assertNull(NexoDestination.fromRoute(null))
    }

    @Test
    fun `options es el acceso al resto de pantallas`() {
        val secondary = setOf(
            NexoDestination.SETTINGS,
            NexoDestination.DIAGNOSTICS,
            NexoDestination.UPDATES,
            NexoDestination.ABOUT,
        )
        assertTrue(secondary.all { it != NexoDestination.START })
        assertTrue(secondary.all { it != NexoDestination.OPTIONS })
    }
}
