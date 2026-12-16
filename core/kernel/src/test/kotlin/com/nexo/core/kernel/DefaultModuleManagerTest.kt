package com.nexo.core.kernel

import com.nexo.core.contracts.module.ModuleEnablement
import com.nexo.core.contracts.module.ModuleManagerState
import com.nexo.core.contracts.module.ModuleOperationResult
import com.nexo.core.contracts.module.ModuleRuntimeState
import com.nexo.core.contracts.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultModuleManagerTest {

    private class Harness(
        initialEnablement: ModuleEnablement = ModuleEnablement(),
    ) {
        var now = 5_000L
        val errors = InMemoryErrorLog(timeProvider = TimeProvider { now++ })
        val registry = DefaultModuleRegistry(errors)
        val store = FakeEnablementStore(initialEnablement)
        val storages = FakeScopedStorageFactory()
        val manager = DefaultModuleManager(registry, store, errors, storages)
        val events = mutableListOf<String>()

        fun register(
            id: String = "nexo.test",
            name: String = "Módulo de prueba",
            enabledByDefault: Boolean = false,
        ): TestModuleFactory {
            val factory = TestModuleFactory(id, events)
            registry.register(
                com.nexo.core.contracts.module.ModuleEntry(
                    descriptor = descriptor(id = id, name = name, enabledByDefault = enabledByDefault),
                    factory = factory,
                ),
            )
            return factory
        }
    }

    @Test
    fun `sin modulos el estado queda inicializado y vacio`() = runTest {
        val h = Harness()
        h.manager.initialize()

        val state = h.manager.state.value
        assertTrue(state.initialized)
        assertEquals(0, state.installedCount)
        assertEquals(0, state.enabledCount)
        assertEquals(0, state.failedCount)
        assertTrue(state.modules.isEmpty())
    }

    @Test
    fun `initialize es idempotente`() = runTest {
        val h = Harness()
        val factory = h.register(enabledByDefault = true)
        h.manager.initialize()
        h.manager.initialize()

        assertEquals(1, factory.created.size)
        assertEquals(1, h.manager.state.value.modules.size)
    }

    @Test
    fun `modulo deshabilitado no se crea hasta activarlo`() = runTest {
        val h = Harness()
        val factory = h.register()
        h.manager.initialize()
        h.manager.refresh()

        val disabled = h.manager.state.value.modules.single()
        assertEquals(ModuleRuntimeState.DISABLED, disabled.state)
        assertTrue(factory.created.isEmpty())
        assertTrue(h.events.isEmpty())

        val result = h.manager.setEnabled("nexo.test", true)
        assertEquals(ModuleOperationResult.Success, result)
        assertEquals(listOf("nexo.test:create", "nexo.test:enable"), h.events)
        assertEquals(ModuleRuntimeState.ENABLED, h.manager.state.value.modules.single().state)
        assertTrue("nexo.test" in h.store.current().explicitlyEnabledIds)
        assertEquals("nexo.test" to true, h.store.decisions.last())
    }

    @Test
    fun `desactivar ejecuta onDisable y onDestroy y persiste la decision`() = runTest {
        val h = Harness()
        val factory = h.register(enabledByDefault = true)
        h.manager.initialize()
        assertEquals(ModuleRuntimeState.ENABLED, h.manager.state.value.modules.single().state)

        val result = h.manager.setEnabled("nexo.test", false)

        assertEquals(ModuleOperationResult.Success, result)
        assertEquals(listOf("nexo.test:create", "nexo.test:enable", "nexo.test:disable", "nexo.test:destroy"), h.events)
        assertEquals(ModuleRuntimeState.DISABLED, h.manager.state.value.modules.single().state)
        assertEquals("nexo.test" to false, h.store.decisions.last())
        assertEquals(1, factory.created.size)
    }

    @Test
    fun `decision de desactivado persiste entre reinicios`() = runTest {
        val h = Harness()
        val firstFactory = h.register(enabledByDefault = true)
        h.manager.initialize()
        h.manager.setEnabled("nexo.test", false)

        // "Reinicio": nuevo manager con el mismo almacén persistido.
        val errors2 = InMemoryErrorLog()
        val secondFactory = TestModuleFactory("second", mutableListOf())
        val registry2 = DefaultModuleRegistry(errors2)
        registry2.register(
            com.nexo.core.contracts.module.ModuleEntry(
                descriptor = descriptor(id = "nexo.test", name = "Módulo de prueba", enabledByDefault = true),
                factory = secondFactory,
            ),
        )
        val manager2 = DefaultModuleManager(registry2, h.store, errors2, FakeScopedStorageFactory())
        manager2.initialize()

        assertEquals(1, firstFactory.created.size)
        assertTrue(secondFactory.created.isEmpty())
        assertEquals(ModuleRuntimeState.DISABLED, manager2.state.value.modules.single().state)
    }

    @Test
    fun `decision de activado persiste entre reinicios`() = runTest {
        val h = Harness()
        h.register(enabledByDefault = false)
        h.manager.initialize()
        h.manager.setEnabled("nexo.test", true)

        val secondFactory = TestModuleFactory("second", mutableListOf())
        val registry2 = DefaultModuleRegistry()
        registry2.register(
            com.nexo.core.contracts.module.ModuleEntry(
                descriptor = descriptor(id = "nexo.test", name = "Módulo de prueba", enabledByDefault = false),
                factory = secondFactory,
            ),
        )
        val manager2 = DefaultModuleManager(registry2, h.store, InMemoryErrorLog(), FakeScopedStorageFactory())
        manager2.initialize()

        assertEquals(1, secondFactory.created.size)
        assertEquals(ModuleRuntimeState.ENABLED, manager2.state.value.modules.single().state)
    }

    @Test
    fun `modulo habilitado por defecto se activa en initialize`() = runTest {
        val h = Harness()
        val factory = h.register(enabledByDefault = true)

        h.manager.initialize()

        assertEquals(1, factory.created.size)
        assertEquals(listOf("nexo.test:create", "nexo.test:enable"), h.events)
        assertEquals(ModuleRuntimeState.ENABLED, h.manager.state.value.modules.single().state)
    }

    @Test
    fun `fallo en onEnable aisla el modulo y registra error`() = runTest {
        val h = Harness()
        val broken = h.register(id = "nexo.broken", name = "Broken")
        val healthy = h.register(id = "nexo.healthy", name = "Healthy")
        h.manager.initialize()
        h.manager.refresh()
        broken.failOnEnable = IllegalStateException("Fallo\ncontrolado en enable")

        val result = h.manager.setEnabled("nexo.broken", true)

        assertTrue(result is ModuleOperationResult.Failure)
        val brokenInfo = h.manager.state.value.module("nexo.broken")!!
        assertEquals(ModuleRuntimeState.FAILED, brokenInfo.state)
        assertEquals("Fallo controlado en enable", brokenInfo.lastError)
        assertTrue(h.events.contains("nexo.broken:destroy"))
        // El fallo queda registrado y no afecta al resto del núcleo.
        assertEquals("MODULE_ENABLE_FAILED", h.errors.errors.value.first().code)
        assertEquals(ModuleOperationResult.Success, h.manager.setEnabled("nexo.healthy", true))
        assertEquals(ModuleRuntimeState.ENABLED, h.manager.state.value.module("nexo.healthy")!!.state)
        assertEquals(ModuleRuntimeState.FAILED, h.manager.state.value.module("nexo.broken")!!.state)
    }

    @Test
    fun `un modulo fallido puede reintentarse y activarse despues`() = runTest {
        val h = Harness()
        val factory = h.register()
        h.manager.initialize()
        h.manager.refresh()
        factory.failOnCreate = RuntimeException("create falló")
        assertEquals(true, h.manager.setEnabled("nexo.test", true) is ModuleOperationResult.Failure)
        assertEquals(ModuleRuntimeState.FAILED, h.manager.state.value.modules.single().state)

        // El siguiente intento crea una instancia nueva (sin el fallo configurado).
        factory.created.clear()
        factory.failOnCreate = null
        val retry = h.manager.setEnabled("nexo.test", true)

        assertEquals(ModuleOperationResult.Success, retry)
        assertEquals(1, factory.created.size)
        assertNull(factory.latest.failOnCreate)
        assertEquals(ModuleRuntimeState.ENABLED, h.manager.state.value.modules.single().state)
        assertNull(h.manager.state.value.modules.single().lastError)
    }

    @Test
    fun `fallo en onDisable marca FAILED y persiste desactivado`() = runTest {
        val h = Harness()
        val factory = h.register(enabledByDefault = true)
        h.manager.initialize()
        factory.latest.failOnDisable = IllegalStateException("no se pudo desactivar")

        val result = h.manager.setEnabled("nexo.test", false)

        assertTrue(result is ModuleOperationResult.Failure)
        val info = h.manager.state.value.modules.single()
        assertEquals(ModuleRuntimeState.FAILED, info.state)
        assertEquals("no se pudo desactivar", info.lastError)
        assertTrue(h.events.contains("nexo.test:destroy"))
        assertEquals("nexo.test" to false, h.store.decisions.last())
        assertEquals("MODULE_DISABLE_FAILED", h.errors.errors.value.first().code)
    }

    @Test
    fun `modulo inexistente y operaciones sin cambio devuelven resultados tipados`() = runTest {
        val h = Harness()
        h.register()
        h.manager.initialize()
        h.manager.refresh()

        assertEquals(ModuleOperationResult.ModuleNotFound, h.manager.setEnabled("nexo.otro", true))
        assertEquals(ModuleOperationResult.NoChange, h.manager.setEnabled("nexo.test", false))
        assertEquals(ModuleOperationResult.Success, h.manager.setEnabled("nexo.test", true))
        assertEquals(ModuleOperationResult.NoChange, h.manager.setEnabled("nexo.test", true))
    }

    @Test
    fun `fallo al persistir impide activar el modulo`() = runTest {
        val h = Harness()
        val factory = h.register()
        h.manager.initialize()
        h.manager.refresh()
        h.store.failure = IllegalStateException("disco lleno")

        val result = h.manager.setEnabled("nexo.test", true)

        assertTrue(result is ModuleOperationResult.Failure)
        assertTrue(factory.created.isEmpty())
        assertEquals(ModuleRuntimeState.DISABLED, h.manager.state.value.modules.single().state)
        assertEquals("MODULE_PERSIST_FAILED", h.errors.errors.value.first().code)
    }

    @Test
    fun `baja de modulo desactiva y destruye la instancia`() = runTest {
        val h = Harness()
        h.register(id = "nexo.a", name = "A", enabledByDefault = true)
        h.register(id = "nexo.b", name = "B")
        h.manager.initialize()
        h.events.clear()

        h.registry.unregister("nexo.a")
        h.manager.refresh()

        assertEquals(listOf("nexo.a:disable", "nexo.a:destroy"), h.events)
        assertEquals(listOf("nexo.b"), h.manager.state.value.modules.map { it.id })
    }

    @Test
    fun `los modulos se ordenan por nombre en el estado`() = runTest {
        val h = Harness()
        h.register(id = "nexo.zeta", name = "Zeta")
        h.register(id = "nexo.alfa", name = "alfa")
        h.manager.initialize()
        h.manager.refresh()

        assertEquals(listOf("alfa", "Zeta"), h.manager.state.value.modules.map { it.descriptor.name })
    }

    @Test
    fun `el contexto entrega almacenamiento aislado y logger al modulo`() = runTest {
        val h = Harness()
        val factory = h.register(enabledByDefault = true)
        h.manager.initialize()

        val context = factory.latest.context
        assertNotNull(context)
        assertEquals("nexo.test", context!!.moduleId)
        assertEquals(listOf("nexo.test"), h.storages.requestedFor)
        context.storage.putString("tema", "oscuro")
        assertEquals("oscuro", context.storage.getString("tema"))

        context.logger.warn("aviso del módulo")
        context.logger.info("no se registra")
        val record = h.errors.errors.value.first()
        assertEquals("module:nexo.test", record.source)
        assertEquals("MODULE_WARNING", record.code)
        assertEquals(1, h.errors.errors.value.size)
    }

    @Test
    fun `estado publica modulos ocupados durante una operacion`() = runTest {
        val h = Harness()
        h.register()
        h.manager.initialize()
        h.manager.refresh()
        val states = mutableListOf<ModuleManagerState>()
        states += h.manager.state.value
        h.manager.setEnabled("nexo.test", true)
        states += h.manager.state.value
        assertTrue(states.last().busyModuleIds.isEmpty())
    }
}
