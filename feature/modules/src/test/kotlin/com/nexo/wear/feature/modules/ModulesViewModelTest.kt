package com.nexo.wear.feature.modules

import com.nexo.core.contracts.module.AvailableModule
import com.nexo.core.contracts.module.ModuleCapability
import com.nexo.core.contracts.module.ModuleCatalog
import com.nexo.core.contracts.module.ModuleDescriptor
import com.nexo.core.contracts.module.ModuleInfo
import com.nexo.core.contracts.module.ModuleManager
import com.nexo.core.contracts.module.ModuleManagerState
import com.nexo.core.contracts.module.ModuleOperationResult
import com.nexo.core.contracts.module.ModuleOrigin
import com.nexo.core.contracts.module.ModuleRuntimeState
import com.nexo.core.contracts.version.SemanticVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModulesViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeManager(initial: ModuleManagerState) : ModuleManager {
        val mutable = MutableStateFlow(initial)
        override val state: StateFlow<ModuleManagerState> = mutable
        var refreshCount = 0
        var nextResult: ModuleOperationResult = ModuleOperationResult.Success
        var throwOnSetEnabled: Exception? = null
        val calls = mutableListOf<Pair<String, Boolean>>()

        override suspend fun initialize() = Unit

        override suspend fun refresh() {
            refreshCount++
        }

        override suspend fun setEnabled(moduleId: String, enabled: Boolean): ModuleOperationResult {
            calls += moduleId to enabled
            throwOnSetEnabled?.let { throw it }
            if (nextResult == ModuleOperationResult.Success) {
                mutable.value = mutable.value.copy(
                    modules = mutable.value.modules.map { info ->
                        if (info.id == moduleId) {
                            info.copy(state = if (enabled) ModuleRuntimeState.ENABLED else ModuleRuntimeState.DISABLED)
                        } else {
                            info
                        }
                    },
                )
            }
            return nextResult
        }
    }

    private class FakeCatalog(initial: List<AvailableModule> = emptyList()) : ModuleCatalog {
        override val modules: StateFlow<List<AvailableModule>> = MutableStateFlow(initial)
    }

    private fun moduleInfo(
        id: String,
        name: String = id,
        state: ModuleRuntimeState = ModuleRuntimeState.DISABLED,
    ) = ModuleInfo(
        descriptor = ModuleDescriptor(
            id = id,
            name = name,
            version = SemanticVersion(1, 2, 3),
            description = "Descripción de $name",
            author = "NEXO",
            capabilities = setOf(ModuleCapability("cap_a", "Capacidad A")),
        ),
        origin = ModuleOrigin.BUILT_IN,
        state = state,
        lastError = if (state == ModuleRuntimeState.FAILED) "fallo controlado" else null,
    )

    @Test
    fun `mensaje de estado vacio es exacto`() {
        assertEquals(
            "No tienes módulos instalados. Explora las futuras actualizaciones de NEXO para ampliar sus capacidades.",
            EMPTY_MODULES_MESSAGE,
        )
    }

    @Test
    fun `estado vacio refleja gestor sin modulos y catalogo vacio`() = runTest {
        val manager = FakeManager(ModuleManagerState(initialized = true))
        val viewModel = ModulesViewModel(manager, FakeCatalog())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.installed.isEmpty())
        assertTrue(state.available.isEmpty())
        assertTrue(state.initialized)
        assertNull(state.feedback)
        assertEquals(1, manager.refreshCount)
    }

    @Test
    fun `mapea modulos instalados y disponibles a la interfaz`() = runTest {
        val manager = FakeManager(
            ModuleManagerState(
                initialized = true,
                modules = listOf(
                    moduleInfo("nexo.alpha", name = "Alpha", state = ModuleRuntimeState.ENABLED),
                    moduleInfo("nexo.beta", name = "Beta", state = ModuleRuntimeState.FAILED),
                ),
                busyModuleIds = setOf("nexo.beta"),
            ),
        )
        val catalog = FakeCatalog(
            listOf(
                AvailableModule(
                    id = "nexo.future",
                    name = "Futuro",
                    description = "Módulo futuro",
                    latestVersion = SemanticVersion(2, 0, 0),
                ),
            ),
        )
        val viewModel = ModulesViewModel(manager, catalog)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(2, state.installed.size)
        val alpha = state.installed.first { it.id == "nexo.alpha" }
        assertTrue(alpha.enabled)
        assertEquals("1.2.3", alpha.version)
        assertEquals("1.0", alpha.apiVersion)
        assertEquals("Integrado en NEXO", alpha.originLabel)
        assertEquals(listOf("Capacidad A"), alpha.capabilities)
        assertEquals(false, alpha.failed)

        val beta = state.installed.first { it.id == "nexo.beta" }
        assertTrue(beta.failed)
        assertTrue(beta.busy)
        assertEquals("fallo controlado", beta.lastError)

        assertEquals(1, state.available.size)
        assertEquals("Futuro", state.available.single().name)
        assertEquals("2.0.0", state.available.single().latestVersion)
    }

    @Test
    fun `activar y desactivar delegan en el gestor y actualizan el estado`() = runTest {
        val manager = FakeManager(
            ModuleManagerState(initialized = true, modules = listOf(moduleInfo("nexo.alpha"))),
        )
        val viewModel = ModulesViewModel(manager, FakeCatalog())
        advanceUntilIdle()

        viewModel.setEnabled("nexo.alpha", true)
        advanceUntilIdle()

        assertEquals(listOf("nexo.alpha" to true), manager.calls)
        assertTrue(viewModel.uiState.value.installed.single().enabled)

        viewModel.setEnabled("nexo.alpha", false)
        advanceUntilIdle()

        assertEquals("nexo.alpha" to false, manager.calls.last())
        assertEquals(false, viewModel.uiState.value.installed.single().enabled)
        assertNull(viewModel.uiState.value.feedback)
    }

    @Test
    fun `fallo del gestor se muestra como aviso sin romper la pantalla`() = runTest {
        val manager = FakeManager(
            ModuleManagerState(initialized = true, modules = listOf(moduleInfo("nexo.alpha"))),
        )
        manager.nextResult = ModuleOperationResult.Failure("discos llenos")
        val viewModel = ModulesViewModel(manager, FakeCatalog())
        advanceUntilIdle()

        viewModel.setEnabled("nexo.alpha", true)
        advanceUntilIdle()
        assertEquals(
            "No se pudo activar el módulo: discos llenos",
            viewModel.uiState.value.feedback,
        )

        viewModel.setEnabled("nexo.alpha", false)
        advanceUntilIdle()
        assertEquals(
            "No se pudo desactivar el módulo: discos llenos",
            viewModel.uiState.value.feedback,
        )
    }

    @Test
    fun `excepcion inesperada del gestor se convierte en aviso`() = runTest {
        val manager = FakeManager(
            ModuleManagerState(initialized = true, modules = listOf(moduleInfo("nexo.alpha"))),
        )
        manager.throwOnSetEnabled = IllegalStateException("boom")
        val viewModel = ModulesViewModel(manager, FakeCatalog())
        advanceUntilIdle()

        viewModel.setEnabled("nexo.alpha", true)
        advanceUntilIdle()

        assertEquals("La operación sobre el módulo no se completó.", viewModel.uiState.value.feedback)
        assertEquals(false, viewModel.uiState.value.installed.single().enabled)
    }
}
