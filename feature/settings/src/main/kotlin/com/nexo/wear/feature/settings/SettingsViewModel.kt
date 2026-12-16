package com.nexo.wear.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nexo.core.contracts.diagnostics.AppInfoProvider
import com.nexo.core.contracts.diagnostics.ConnectivityMonitor
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.settings.NexoSettings
import com.nexo.core.contracts.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado de la pantalla de ajustes. */
data class SettingsUiState(
    val appName: String = "NEXO",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val packageName: String = "",
    val coreVersion: String = "",
    val moduleApiVersion: String = "",
    val hapticsEnabled: Boolean = true,
    val autoUpdateCheckEnabled: Boolean = false,
    val diagnosticsLoggingEnabled: Boolean = true,
    val connectivity: ConnectivityState = ConnectivityState(),
    val preferencesLoaded: Boolean = false,
    val feedback: String? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val appInfoProvider: AppInfoProvider,
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        connectivityMonitor.state,
        feedback,
    ) { settings, connectivity, message ->
        appInfoProvider.appInfo.let { info ->
            SettingsUiState(
                appName = info.appName,
                versionName = info.versionName,
                versionCode = info.versionCode,
                packageName = info.packageName,
                coreVersion = info.coreVersion.toString(),
                moduleApiVersion = info.moduleApiVersion.toString(),
                hapticsEnabled = settings.hapticsEnabled,
                autoUpdateCheckEnabled = settings.autoUpdateCheckEnabled,
                diagnosticsLoggingEnabled = settings.diagnosticsLoggingEnabled,
                connectivity = connectivity,
                preferencesLoaded = true,
                feedback = message,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = initialValue(),
    )

    init {
        connectivityMonitor.refresh()
    }

    fun setHapticsEnabled(enabled: Boolean) {
        savePreference("No se pudo guardar la preferencia de vibración.") {
            settingsRepository.setHapticsEnabled(enabled)
        }
    }

    fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        savePreference("No se pudo guardar la preferencia de actualizaciones.") {
            settingsRepository.setAutoUpdateCheckEnabled(enabled)
        }
    }

    fun setDiagnosticsLoggingEnabled(enabled: Boolean) {
        savePreference("No se pudo guardar la preferencia de diagnóstico.") {
            settingsRepository.setDiagnosticsLoggingEnabled(enabled)
        }
    }

    fun refreshConnectivity() {
        connectivityMonitor.refresh()
    }

    fun clearFeedback() {
        feedback.value = null
    }

    private fun savePreference(errorMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                feedback.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback.value = errorMessage
            }
        }
    }

    private fun initialValue(): SettingsUiState {
        val info = appInfoProvider.appInfo
        return SettingsUiState(
            appName = info.appName,
            versionName = info.versionName,
            versionCode = info.versionCode,
            packageName = info.packageName,
            coreVersion = info.coreVersion.toString(),
            moduleApiVersion = info.moduleApiVersion.toString(),
            connectivity = connectivityMonitor.state.value,
        )
    }

    companion object {
        fun factory(
            settingsRepository: SettingsRepository,
            connectivityMonitor: ConnectivityMonitor,
            appInfoProvider: AppInfoProvider,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(settingsRepository, connectivityMonitor, appInfoProvider) }
        }
    }
}
