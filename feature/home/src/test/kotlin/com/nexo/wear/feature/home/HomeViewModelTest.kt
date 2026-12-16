package com.nexo.wear.feature.home

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.AppInfo
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.diagnostics.DiagnosticItem
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.contracts.diagnostics.DiagnosticsService
import com.nexo.core.contracts.diagnostics.DiagnosticsSnapshot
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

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
        override suspend fun initialize() = Unit
        override suspend fun refresh() = Unit
        override suspend fun setEnabled(moduleId: String, enabled: Boolean): ModuleOperationResult =
            ModuleOperationResult.Success
    }

    private fun snapshot(overall: DiagnosticStatus = DiagnosticStatus.OK) = DiagnosticsSnapshot(
        generatedAtEpochMillis = 0L,
        overallStatus = overall,
        core = DiagnosticItem("core", "Núcleo", DiagnosticStatus.OK, "ok"),
        storage = DiagnosticItem("storage", "Almacenamiento", DiagnosticStatus.OK, "ok"),
        registry = DiagnosticItem("registry", "Registro", DiagnosticStatus.OK, "ok"),
        services = emptyList(),
        errors = emptyList(),
        connectivity = ConnectivityState(),
        appInfo = AppInfo(
            appName = "NEXO",
            packageName = "com.nexo.wear",
            versionName = "1.0.0",
            versionCode = 1,
            debuggable = true,
            coreVersion = NexoCore.VERSION,
            moduleApiVersion = NexoCore.MODULE_API_VERSION,
        ),
        installedModuleCount = 0,
        availableModuleCount = 0,
    )

    private class FakeDiagnostics(initial: DiagnosticsSnapshot) : DiagnosticsService {
        val mutable = MutableStateFlow(initial)
        override val snapshot: StateFlow<DiagnosticsSnapshot> = mutable
        var refreshCount = 0
        override suspend fun refresh() {
            refreshCount++
        }
    }

    private fun moduleInfo(id: String, state: ModuleRuntimeState) = ModuleInfo(
        descriptor = ModuleDescriptor(
            id = id,
            name = id,
            version = SemanticVersion(1, 0, 0),
            description = "desc",
            author = "NEXO",
        ),
        origin = ModuleOrigin.BUILT_IN,
        state = state,
    )

    @Test
    fun `estado de inicio refleja nucleo y cero modulos`() = runTest {
        val viewModel = HomeViewModel(
            moduleManager = FakeManager(ModuleManagerState(initialized = true)),
            diagnosticsService = FakeDiagnostics(snapshot()),
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("1.0.0", state.appVersion)
        assertEquals("1.0.0", state.coreVersion)
        assertEquals(0, state.installedModuleCount)
        assertEquals(0, state.enabledModuleCount)
        assertEquals(DiagnosticStatus.OK, state.overallStatus)
        assertEquals(true, state.initialized)
    }

    @Test
    fun `estado de inicio se actualiza con modulos y avisos de diagnostico`() = runTest {
        val manager = FakeManager(
            ModuleManagerState(
                initialized = true,
                modules = listOf(
                    moduleInfo("nexo.a", ModuleRuntimeState.ENABLED),
                    moduleInfo("nexo.b", ModuleRuntimeState.DISABLED),
                    moduleInfo("nexo.c", ModuleRuntimeState.FAILED),
                ),
            ),
        )
        val diagnostics = FakeDiagnostics(snapshot(overall = DiagnosticStatus.WARNING))
        val viewModel = HomeViewModel(manager, diagnostics)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(3, state.installedModuleCount)
        assertEquals(1, state.enabledModuleCount)
        assertEquals(1, state.failedModuleCount)
        assertEquals(DiagnosticStatus.WARNING, state.overallStatus)

        manager.mutable.value = ModuleManagerState(initialized = true)
        diagnostics.mutable.value = snapshot(overall = DiagnosticStatus.ERROR)
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.installedModuleCount)
        assertEquals(DiagnosticStatus.ERROR, viewModel.uiState.value.overallStatus)
    }
}
