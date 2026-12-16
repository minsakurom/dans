package com.nexo.wear.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.contracts.diagnostics.DiagnosticsService
import com.nexo.core.contracts.module.ModuleManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Estado de la pantalla de inicio. */
data class HomeUiState(
    val appVersion: String = "",
    val coreVersion: String = "",
    val installedModuleCount: Int = 0,
    val enabledModuleCount: Int = 0,
    val failedModuleCount: Int = 0,
    val overallStatus: DiagnosticStatus = DiagnosticStatus.OK,
    val initialized: Boolean = false,
)

class HomeViewModel(
    moduleManager: ModuleManager,
    diagnosticsService: DiagnosticsService,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        moduleManager.state,
        diagnosticsService.snapshot,
    ) { manager, diagnostics ->
        HomeUiState(
            appVersion = diagnostics.appInfo.versionName,
            coreVersion = diagnostics.appInfo.coreVersion.toString(),
            installedModuleCount = manager.installedCount,
            enabledModuleCount = manager.enabledCount,
            failedModuleCount = manager.failedCount,
            overallStatus = diagnostics.overallStatus,
            initialized = manager.initialized,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = HomeUiState(),
    )

    companion object {
        fun factory(
            moduleManager: ModuleManager,
            diagnosticsService: DiagnosticsService,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { HomeViewModel(moduleManager, diagnosticsService) }
        }
    }
}
