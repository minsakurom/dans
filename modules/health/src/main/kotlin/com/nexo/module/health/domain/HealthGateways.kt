package com.nexo.module.health.domain

import com.nexo.core.contracts.module.ModuleScopedStorage
import kotlinx.coroutines.flow.StateFlow

data class HealthCapabilities(
    val heartRateSupported: Boolean = false,
    val stepsDailySupported: Boolean = false,
    val distanceDailySupported: Boolean = false,
    val checked: Boolean = false,
)

data class HealthPermissionState(
    val bodySensorsGranted: Boolean = false,
    val activityRecognitionGranted: Boolean = false,
)

/** Puerta de acceso a Health Services u otro origen de sensores compatible en pruebas. */
interface HealthSensorGateway {
    val capabilities: StateFlow<HealthCapabilities>
    val liveHeartRate: StateFlow<HeartRateSnapshot>
    val dailyActivity: StateFlow<ActivitySnapshot>
    val serviceStatus: StateFlow<HealthServicesStatus>

    suspend fun refreshCapabilities()
    suspend fun startHeartRateMeasure()
    suspend fun stopHeartRateMeasure()
    suspend fun startPassiveUpdates()
    suspend fun stopAll()
}

/** Consulta el estado actual de permisos del módulo sin acoplar Android a la capa de dominio. */
interface HealthPermissionStateProvider {
    val permissionState: StateFlow<HealthPermissionState>
    fun refresh()
}

/** Repositorio local aislado en `ModuleScopedStorage` para historial, FC reciente y ajustes. */
interface HealthHistoryRepository {
    val history: StateFlow<List<DailyHealthSummary>>
    val heartRateHistory: StateFlow<List<HeartRateSample>>
    val preferences: StateFlow<HealthModulePreferences>

    suspend fun bindStorage(storage: ModuleScopedStorage)
    suspend fun unbind()
    suspend fun recordHeartRate(sample: HeartRateSample)
    suspend fun upsertDailySummary(summary: DailyHealthSummary)
    suspend fun updatePreferences(transform: (HealthModulePreferences) -> HealthModulePreferences)
    suspend fun clearAllData()
}
