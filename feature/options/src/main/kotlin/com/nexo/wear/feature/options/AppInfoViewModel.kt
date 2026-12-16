package com.nexo.wear.feature.options

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nexo.core.contracts.diagnostics.AppInfo
import com.nexo.core.contracts.diagnostics.AppInfoProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Datos de la aplicación que comparten las pantallas "Actualizaciones" y "Acerca de". */
data class AppInfoUiState(
    val appName: String = "NEXO",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val packageName: String = "",
    val coreVersion: String = "",
    val moduleApiVersion: String = "",
    val debuggable: Boolean = false,
)

class AppInfoViewModel(
    appInfoProvider: AppInfoProvider,
) : ViewModel() {

    val uiState: StateFlow<AppInfoUiState> = MutableStateFlow(appInfoProvider.appInfo.toUiState())

    companion object {
        fun factory(appInfoProvider: AppInfoProvider): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { AppInfoViewModel(appInfoProvider) }
            }
    }
}

internal fun AppInfo.toUiState(): AppInfoUiState = AppInfoUiState(
    appName = appName,
    versionName = versionName,
    versionCode = versionCode,
    packageName = packageName,
    coreVersion = coreVersion.toString(),
    moduleApiVersion = moduleApiVersion.toString(),
    debuggable = debuggable,
)
