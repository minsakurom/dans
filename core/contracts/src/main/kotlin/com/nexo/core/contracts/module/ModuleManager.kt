package com.nexo.core.contracts.module

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class ModuleRuntimeState {
    DISABLED,
    ENABLED,
    FAILED,
}

/** Estado observable de un módulo instalado. */
data class ModuleInfo(
    val descriptor: ModuleDescriptor,
    val origin: ModuleOrigin,
    val state: ModuleRuntimeState,
    val lastError: String? = null,
) {
    val id: String get() = descriptor.id
    val isEnabled: Boolean get() = state == ModuleRuntimeState.ENABLED
}

data class ModuleManagerState(
    val initialized: Boolean = false,
    val modules: List<ModuleInfo> = emptyList(),
    val busyModuleIds: Set<String> = emptySet(),
) {
    val installedCount: Int get() = modules.size
    val enabledCount: Int get() = modules.count { it.state == ModuleRuntimeState.ENABLED }
    val failedCount: Int get() = modules.count { it.state == ModuleRuntimeState.FAILED }

    fun module(moduleId: String): ModuleInfo? = modules.firstOrNull { it.id == moduleId }
}

sealed interface ModuleOperationResult {
    data object Success : ModuleOperationResult

    data object ModuleNotFound : ModuleOperationResult

    data object NoChange : ModuleOperationResult

    /** Estado que el almacenamiento persistió, pero la operación no pudo completarse. */
    data class Failure(val message: String) : ModuleOperationResult
}

/**
 * Decide si un módulo debe estar activo cuando el usuario no ha guardado una decisión explícita.
 * Las decisiones explícitas (activado/desactivado por el usuario) siempre tienen prioridad.
 */
data class ModuleEnablement(
    val explicitlyEnabledIds: Set<String> = emptySet(),
    val explicitlyDisabledIds: Set<String> = emptySet(),
) {
    fun effectiveEnabled(descriptor: ModuleDescriptor): Boolean = when (descriptor.id) {
        in explicitlyEnabledIds -> true
        in explicitlyDisabledIds -> false
        else -> descriptor.enabledByDefault
    }
}

/** Persistencia de las decisiones de activación del usuario. */
interface ModuleEnablementStore {
    val enablement: Flow<ModuleEnablement>

    suspend fun setDecision(moduleId: String, enabled: Boolean)
}

/**
 * Gestor de módulos: coordina el ciclo de vida, aísla fallos y persiste las decisiones del usuario.
 */
interface ModuleManager {
    val state: StateFlow<ModuleManagerState>

    /** Carga las preferencias persistidas y reconcilia los módulos registrados. Idempotente. */
    suspend fun initialize()

    /** Reconcilia el estado con el registro (altas y bajas de módulos). */
    suspend fun refresh()

    suspend fun setEnabled(moduleId: String, enabled: Boolean): ModuleOperationResult
}
