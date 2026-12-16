package com.nexo.wear.feature.options

import com.nexo.core.contracts.diagnostics.AppInfo
import com.nexo.core.contracts.diagnostics.AppInfoProvider
import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppInfoViewModelTest {

    private class FakeAppInfoProvider(private val info: AppInfo) : AppInfoProvider {
        override val appInfo: AppInfo = info
    }

    private fun sampleInfo() = AppInfo(
        appName = "NEXO",
        packageName = "com.nexo.wear",
        versionName = "1.1.0",
        versionCode = 2L,
        debuggable = true,
        coreVersion = SemanticVersion(1, 0, 0),
        moduleApiVersion = ModuleApiVersion(1, 0),
    )

    @Test
    fun `expone version nucleo api y paquete de la aplicacion`() {
        val viewModel = AppInfoViewModel(FakeAppInfoProvider(sampleInfo()))

        val state = viewModel.uiState.value
        assertEquals("NEXO", state.appName)
        assertEquals("1.1.0", state.versionName)
        assertEquals(2L, state.versionCode)
        assertEquals("com.nexo.wear", state.packageName)
        assertEquals("1.0.0", state.coreVersion)
        assertEquals("1.0", state.moduleApiVersion)
        assertTrue(state.debuggable)
    }

    @Test
    fun `compilacion release se refleja en el estado`() {
        val viewModel = AppInfoViewModel(
            FakeAppInfoProvider(sampleInfo().copy(debuggable = false)),
        )

        assertFalse(viewModel.uiState.value.debuggable)
    }
}
