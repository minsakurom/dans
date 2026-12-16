package com.nexo.wear.feature.modules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nexo.core.contracts.module.ModuleCatalog
import com.nexo.core.contracts.module.ModuleManager
import com.nexo.core.contracts.module.ModuleManagerState
import com.nexo.core.contracts.module.ModuleOperationResult
import com.nexo.core.contracts.module.ModuleOrigin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Mensaje exacto que se muestra cuando no hay módulos instalados.
 * Debe coincidir literalmente con el texto aprobado en los requisitos del producto.
 */
const val EMPTY_MODULES_MESSAGE: String =
    "No tienes módulos instalados. Explora las futuras actualizaciones de NEXO para ampliar sus capacidades."

data class ModuleItemUi(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val author: String,
    val apiVersion: String,
    val originLabel: String,
    val capabilities: List<String>,
    val enabled: Boolean,
    val failed: Boolean,
    val lastError: String?,
    val busy: Boolean,
)

data class AvailableModuleUi(
    val id: String,
    val name: String,
    val description: String,
    val latestVersion: String,
)

data class ModulesUiState(
    val initialized: Boolean = false,
    val installed: List<ModuleItemUi> = emptyList(),
    val available: List<AvailableModuleUi> = emptyList(),
    val feedback: String? = null,
)

class ModulesViewModel(
    private val moduleManager: ModuleManager,
    moduleCatalog: ModuleCatalog,
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ModulesUiState> = combine(
        moduleManager.state,
        moduleCatalog.modules,
        feedback,
    ) { managerState, available, message ->
        managerState.toUiState(available.map { it.toUi() }, message)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ModulesUiState(),
    )

    init {
        viewModelScope.launch {
            try {
                moduleManager.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback.value = "No se pudo actualizar la lista de módulos."
            }
        }
    }

    fun setEnabled(moduleId: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                when (val result = moduleManager.setEnabled(moduleId, enabled)) {
                    is ModuleOperationResult.Failure -> {
                        feedback.value = "No se pudo ${if (enabled) "activar" else "desactivar"} el módulo: ${result.message}"
                    }
                    ModuleOperationResult.ModuleNotFound -> {
                        feedback.value = "El módulo ya no está registrado."
                    }
                    ModuleOperationResult.NoChange,
                    ModuleOperationResult.Success,
                    -> feedback.value = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback.value = "La operación sobre el módulo no se completó."
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                moduleManager.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback.value = "No se pudo actualizar la lista de módulos."
            }
        }
    }

    companion object {
        fun factory(
            moduleManager: ModuleManager,
            moduleCatalog: ModuleCatalog,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ModulesViewModel(moduleManager, moduleCatalog) }
        }
    }
}

private fun ModuleManagerState.toUiState(
    available: List<AvailableModuleUi>,
    feedback: String?,
) = ModulesUiState(
    initialized = initialized,
    installed = modules.map { info ->
        ModuleItemUi(
            id = info.id,
            name = info.descriptor.name,
            version = info.descriptor.version.toString(),
            description = info.descriptor.description,
            author = info.descriptor.author,
            apiVersion = info.descriptor.apiVersion.toString(),
            originLabel = info.origin.displayName(),
            capabilities = info.descriptor.capabilities.map { it.description }.sorted(),
            enabled = info.isEnabled,
            failed = info.state == com.nexo.core.contracts.module.ModuleRuntimeState.FAILED,
            lastError = info.lastError,
            busy = info.id in busyModuleIds,
        )
    },
    available = available,
    feedback = feedback,
)

private fun ModuleOrigin.displayName(): String = when (this) {
    ModuleOrigin.BUILT_IN -> "Integrado en NEXO"
    ModuleOrigin.BUNDLED -> "Incluido con la aplicación"
    ModuleOrigin.CATALOG -> "Catálogo de módulos"
}

private fun com.nexo.core.contracts.module.AvailableModule.toUi() = AvailableModuleUi(
    id = id,
    name = name,
    description = description,
    latestVersion = latestVersion.toString(),
)
