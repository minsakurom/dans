package com.nexo.wear.feature.settings

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.AppInfo
import com.nexo.core.contracts.diagnostics.AppInfoProvider
import com.nexo.core.contracts.diagnostics.ConnectivityMonitor
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.diagnostics.NetworkTransport
import com.nexo.core.contracts.settings.NexoSettings
import com.nexo.core.contracts.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeSettingsRepository(initial: NexoSettings = NexoSettings()) : SettingsRepository {
        val mutable = MutableStateFlow(initial)
        override val settings: Flow<NexoSettings> = mutable
        var failWrites = false
        val calls = mutableListOf<String>()

        override suspend fun setHapticsEnabled(enabled: Boolean) {
            calls += "haptics:$enabled"
            if (failWrites) throw IllegalStateException("disco lleno")
            mutable.value = mutable.value.copy(hapticsEnabled = enabled)
        }

        override suspend fun setAutoUpdateCheckEnabled(enabled: Boolean) {
            calls += "autoUpdate:$enabled"
            if (failWrites) throw IllegalStateException("disco lleno")
            mutable.value = mutable.value.copy(autoUpdateCheckEnabled = enabled)
        }

        override suspend fun setDiagnosticsLoggingEnabled(enabled: Boolean) {
            calls += "diagnostics:$enabled"
            if (failWrites) throw IllegalStateException("disco lleno")
            mutable.value = mutable.value.copy(diagnosticsLoggingEnabled = enabled)
        }
    }

    private class FakeConnectivity(initial: ConnectivityState = ConnectivityState()) : ConnectivityMonitor {
        val mutable = MutableStateFlow(initial)
        override val state: StateFlow<ConnectivityState> = mutable
        var refreshCount = 0
        override fun refresh() {
            refreshCount++
        }
    }

    private val appInfo = AppInfo(
        appName = "NEXO",
        packageName = "com.nexo.wear",
        versionName = "1.0.0",
        versionCode = 1,
        debuggable = true,
        coreVersion = NexoCore.VERSION,
        moduleApiVersion = NexoCore.MODULE_API_VERSION,
    )

    private val appInfoProvider = object : AppInfoProvider {
        override val appInfo: AppInfo = this@SettingsViewModelTest.appInfo
    }

    @Test
    fun `expone info de app, conectividad y preferencias por defecto`() = runTest {
        val connectivity = FakeConnectivity(
            ConnectivityState(isConnected = true, transport = NetworkTransport.WIFI),
        )
        val viewModel = SettingsViewModel(
            settingsRepository = FakeSettingsRepository(),
            connectivityMonitor = connectivity,
            appInfoProvider = appInfoProvider,
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("NEXO", state.appName)
        assertEquals("1.0.0", state.versionName)
        assertEquals(1L, state.versionCode)
        assertEquals("com.nexo.wear", state.packageName)
        assertEquals("1.0.0", state.coreVersion)
        assertEquals("1.0", state.moduleApiVersion)
        assertTrue(state.preferencesLoaded)
        assertTrue(state.hapticsEnabled)
        assertFalse(state.autoUpdateCheckEnabled)
        assertTrue(state.diagnosticsLoggingEnabled)
        assertTrue(state.connectivity.isConnected)
        assertEquals(NetworkTransport.WIFI, state.connectivity.transport)
        assertEquals(1, connectivity.refreshCount)
    }

    @Test
    fun `cambiar preferencias delega en el repositorio y actualiza el estado`() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeConnectivity(), appInfoProvider)
        advanceUntilIdle()

        viewModel.setHapticsEnabled(false)
        viewModel.setAutoUpdateCheckEnabled(true)
        viewModel.setDiagnosticsLoggingEnabled(false)
        advanceUntilIdle()

        assertEquals(
            listOf("haptics:false", "autoUpdate:true", "diagnostics:false"),
            repository.calls,
        )
        val state = viewModel.uiState.value
        assertFalse(state.hapticsEnabled)
        assertTrue(state.autoUpdateCheckEnabled)
        assertFalse(state.diagnosticsLoggingEnabled)
        assertNull(state.feedback)
    }

    @Test
    fun `si falla el guardado se conserva el valor previo y se muestra aviso`() = runTest {
        val repository = FakeSettingsRepository()
        repository.failWrites = true
        val viewModel = SettingsViewModel(repository, FakeConnectivity(), appInfoProvider)
        advanceUntilIdle()

        viewModel.setHapticsEnabled(false)
        advanceUntilIdle()
        assertEquals("No se pudo guardar la preferencia de vibración.", viewModel.uiState.value.feedback)
        assertTrue(viewModel.uiState.value.hapticsEnabled)

        viewModel.setAutoUpdateCheckEnabled(true)
        advanceUntilIdle()
        assertEquals("No se pudo guardar la preferencia de actualizaciones.", viewModel.uiState.value.feedback)

        viewModel.setDiagnosticsLoggingEnabled(false)
        advanceUntilIdle()
        assertEquals("No se pudo guardar la preferencia de diagnóstico.", viewModel.uiState.value.feedback)
        assertTrue(viewModel.uiState.value.diagnosticsLoggingEnabled)
    }

    @Test
    fun `actualizar conectividad refleja el nuevo estado`() = runTest {
        val connectivity = FakeConnectivity()
        val viewModel = SettingsViewModel(FakeSettingsRepository(), connectivity, appInfoProvider)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.connectivity.isConnected)

        connectivity.mutable.value = ConnectivityState(
            isConnected = true,
            isInternetValidated = true,
            transport = NetworkTransport.CELLULAR,
            isMetered = true,
        )
        viewModel.refreshConnectivity()
        advanceUntilIdle()

        assertEquals(2, connectivity.refreshCount)
        assertTrue(viewModel.uiState.value.connectivity.isConnected)
        assertEquals(NetworkTransport.CELLULAR, viewModel.uiState.value.connectivity.transport)
    }
}
