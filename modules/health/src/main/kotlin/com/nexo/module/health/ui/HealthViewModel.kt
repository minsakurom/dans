package com.nexo.module.health.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nexo.module.health.domain.ActivitySnapshot
import com.nexo.module.health.domain.DailyHealthSummary
import com.nexo.module.health.domain.HealthCapabilities
import com.nexo.module.health.domain.HealthHistoryRepository
import com.nexo.module.health.domain.HealthInsight
import com.nexo.module.health.domain.HealthInsightsEngine
import com.nexo.module.health.domain.HealthModulePreferences
import com.nexo.module.health.domain.HealthPermissionState
import com.nexo.module.health.domain.HealthPermissionStateProvider
import com.nexo.module.health.domain.HealthReminderConfig
import com.nexo.module.health.domain.HealthSensorGateway
import com.nexo.module.health.domain.HealthServicesStatus
import com.nexo.module.health.domain.HeartRateSample
import com.nexo.module.health.domain.HeartRateSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HealthUiState(
    val moduleEnabled: Boolean = false,
    val serviceStatus: HealthServicesStatus = HealthServicesStatus.MODULE_DISABLED,
    val capabilities: HealthCapabilities = HealthCapabilities(),
    val permissions: HealthPermissionState = HealthPermissionState(),
    val heartRate: HeartRateSnapshot = HeartRateSnapshot(),
    val activity: ActivitySnapshot = ActivitySnapshot(),
    val dailyHistory: List<DailyHealthSummary> = emptyList(),
    val heartRateHistory: List<HeartRateSample> = emptyList(),
    val insights: List<HealthInsight> = emptyList(),
    val preferences: HealthModulePreferences = HealthModulePreferences(),
    val feedback: String? = null,
)

class HealthViewModel(
    private val sensorGateway: HealthSensorGateway,
    private val historyRepository: HealthHistoryRepository,
    private val permissionProvider: HealthPermissionStateProvider,
    private val moduleEnabled: StateFlow<Boolean>,
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)

    private val sensorFlow = combine(
        moduleEnabled,
        sensorGateway.serviceStatus,
        sensorGateway.capabilities,
        permissionProvider.permissionState,
        sensorGateway.liveHeartRate,
    ) { enabled, status, caps, perms, hr ->
        SensorBundle(enabled, status, caps, perms, hr)
    }

    private val dataFlow = combine(
        sensorGateway.dailyActivity,
        historyRepository.history,
        historyRepository.heartRateHistory,
        historyRepository.preferences,
        feedback,
    ) { activity, history, hrHistory, prefs, msg ->
        DataBundle(activity, history, hrHistory, prefs, msg)
    }

    val uiState: StateFlow<HealthUiState> = combine(sensorFlow, dataFlow) { sensors, data ->
        val effectiveStatus = if (!sensors.enabled) {
            HealthServicesStatus.MODULE_DISABLED
        } else {
            sensors.status
        }
        val insights = HealthInsightsEngine.generate(
            today = data.activity,
            history = data.history,
            preferences = data.prefs,
        )
        HealthUiState(
            moduleEnabled = sensors.enabled,
            serviceStatus = effectiveStatus,
            capabilities = sensors.caps,
            permissions = sensors.perms,
            heartRate = sensors.hr,
            activity = data.activity,
            dailyHistory = data.history,
            heartRateHistory = data.hrHistory,
            insights = insights,
            preferences = data.prefs,
            feedback = data.msg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = HealthUiState(),
    )

    fun refreshPermissionsAndCapabilities() {
        permissionProvider.refresh()
        if (!moduleEnabled.value) return
        viewModelScope.launch {
            try {
                sensorGateway.refreshCapabilities()
                if (historyRepository.preferences.value.passiveTrackingEnabled) {
                    sensorGateway.startPassiveUpdates()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback.value = "No se pudo actualizar el estado de los sensores."
            }
        }
    }

    fun startHeartRateMeasure() {
        if (!moduleEnabled.value) {
            feedback.value = "Activa Nexo Health para medir la frecuencia cardíaca."
            return
        }
        viewModelScope.launch {
            try {
                sensorGateway.startHeartRateMeasure()
                feedback.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback.value = "No se pudo iniciar la medición."
            }
        }
    }

    fun stopHeartRateMeasure() {
        viewModelScope.launch {
            try {
                sensorGateway.stopHeartRateMeasure()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silencioso al detener para no bloquear salida de pantalla.
            }
        }
    }

    fun setPassiveTrackingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            historyRepository.updatePreferences { it.copy(passiveTrackingEnabled = enabled) }
            if (moduleEnabled.value) {
                if (enabled) sensorGateway.startPassiveUpdates() else sensorGateway.stopAll()
            }
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            historyRepository.updatePreferences { prefs ->
                prefs.copy(reminder = prefs.reminder.copy(enabled = enabled))
            }
        }
    }

    fun setReminderIntervalMinutes(minutes: Int) {
        val bounded = minutes.coerceIn(15, 240)
        viewModelScope.launch {
            historyRepository.updatePreferences { prefs ->
                prefs.copy(reminder = HealthReminderConfig(enabled = prefs.reminder.enabled, intervalMinutes = bounded))
            }
        }
    }

    fun clearLocalData() {
        viewModelScope.launch {
            try {
                historyRepository.clearAllData()
                feedback.value = "Datos locales de salud eliminados."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                feedback.value = "No se pudieron eliminar los datos locales."
            }
        }
    }

    fun dismissFeedback() {
        feedback.value = null
    }

    private data class SensorBundle(
        val enabled: Boolean,
        val status: HealthServicesStatus,
        val caps: HealthCapabilities,
        val perms: HealthPermissionState,
        val hr: HeartRateSnapshot,
    )

    private data class DataBundle(
        val activity: ActivitySnapshot,
        val history: List<DailyHealthSummary>,
        val hrHistory: List<HeartRateSample>,
        val prefs: HealthModulePreferences,
        val msg: String?,
    )

    companion object {
        fun factory(
            sensorGateway: HealthSensorGateway,
            historyRepository: HealthHistoryRepository,
            permissionProvider: HealthPermissionStateProvider,
            moduleEnabled: StateFlow<Boolean>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HealthViewModel(
                    sensorGateway = sensorGateway,
                    historyRepository = historyRepository,
                    permissionProvider = permissionProvider,
                    moduleEnabled = moduleEnabled,
                )
            }
        }
    }
}
