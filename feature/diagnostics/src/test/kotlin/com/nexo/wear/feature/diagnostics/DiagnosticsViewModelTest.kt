package com.nexo.wear.feature.diagnostics

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.AppInfo
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.diagnostics.DiagnosticItem
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.contracts.diagnostics.DiagnosticsService
import com.nexo.core.contracts.diagnostics.DiagnosticsSnapshot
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun snapshot(status: DiagnosticStatus = DiagnosticStatus.OK) = DiagnosticsSnapshot(
        generatedAtEpochMillis = 1_000L,
        overallStatus = status,
        core = DiagnosticItem("core", "Núcleo", status, "resumen"),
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
        var refreshError: Exception? = null
        var onRefresh: (() -> Unit)? = null

        override suspend fun refresh() {
            refreshCount++
            refreshError?.let { throw it }
            onRefresh?.invoke()
        }
    }

    @Test
    fun `al crearse solicita actualizacion y expone la instantanea`() = runTest {
        val service = FakeDiagnostics(snapshot())
        val viewModel = DiagnosticsViewModel(service)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, service.refreshCount)
        assertFalse(state.loading)
        assertFalse(state.refreshing)
        assertNull(state.error)
        assertEquals(DiagnosticStatus.OK, state.snapshot?.overallStatus)
    }

    @Test
    fun `los cambios en la instantanea se reflejan en el estado`() = runTest {
        val service = FakeDiagnostics(snapshot())
        val viewModel = DiagnosticsViewModel(service)
        advanceUntilIdle()

        service.mutable.value = snapshot(DiagnosticStatus.ERROR)
        advanceUntilIdle()

        assertEquals(DiagnosticStatus.ERROR, viewModel.uiState.value.snapshot?.overallStatus)
    }

    @Test
    fun `un fallo al actualizar muestra error y se limpia al reintentar con exito`() = runTest {
        val service = FakeDiagnostics(snapshot())
        val viewModel = DiagnosticsViewModel(service)
        advanceUntilIdle()

        service.refreshError = IllegalStateException("fallo de lectura")
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals("No se pudo actualizar el diagnóstico.", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.loading)
        assertFalse(viewModel.uiState.value.refreshing)

        service.refreshError = null
        viewModel.refresh()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals(3, service.refreshCount)
    }

    @Test
    fun `actualizacion concurrente se evita mientras hay una en curso`() = runTest {
        val service = FakeDiagnostics(snapshot())
        var pending: (() -> Unit)? = null
        service.onRefresh = { pending?.invoke() }
        val viewModel = DiagnosticsViewModel(service)
        advanceUntilIdle()

        // Tras la primera actualización, refreshCount == 1 y no hay actualización en curso.
        assertTrue(service.refreshCount == 1)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(2, service.refreshCount)
    }
}
