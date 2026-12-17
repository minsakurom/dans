package com.nexo.module.health

import com.nexo.core.contracts.module.ModuleCapability
import com.nexo.core.contracts.module.ModuleContext
import com.nexo.core.contracts.module.ModuleDescriptor
import com.nexo.core.contracts.module.NexoModule
import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import com.nexo.module.health.domain.ActivityCalculator
import com.nexo.module.health.domain.ActivitySnapshot
import com.nexo.module.health.domain.DataOrigin
import com.nexo.module.health.domain.HealthHistoryRepository
import com.nexo.module.health.domain.HealthPermissionStateProvider
import com.nexo.module.health.domain.HealthSensorGateway
import com.nexo.module.health.domain.HeartRateSample
import com.nexo.module.health.domain.HeartRateSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Metadatos del módulo de salud: identificador estable, versión, API y capacidades.
 *
 * El descriptor es la única fuente de verdad que el núcleo usa para registrar el módulo.
 */
object NexoHealthDescriptor {

    const val MODULE_ID = "nexo.health"

    val descriptor: ModuleDescriptor = ModuleDescriptor(
        id = MODULE_ID,
        name = "Nexo Health",
        version = SemanticVersion(1, 0, 0),
        description = "Centro de actividad fisica, frecuencia cardiaca e historial local.",
        author = "NEXO",
        apiVersion = ModuleApiVersion.CURRENT,
        capabilities = setOf(
            ModuleCapability("heart_rate", "Frecuencia cardiaca en tiempo real"),
            ModuleCapability("steps_daily", "Pasos diarios"),
            ModuleCapability("distance_daily", "Distancia diaria"),
        ),
        enabledByDefault = true,
        minCoreVersion = SemanticVersion(1, 0, 0),
    )
}

/**
 * Coordinador del módulo de salud.
 *
 * Expone las dependencias (gateway de sensores, repositorio de historial y proveedor de permisos)
 * y el estado de habilitación del módulo, que el ciclo de vida actualiza.
 */
class NexoHealthCoordinator(
    val sensorGateway: HealthSensorGateway,
    val historyRepository: HealthHistoryRepository,
    val permissionProvider: HealthPermissionStateProvider,
) {
    private val _moduleEnabled = MutableStateFlow(false)
    val moduleEnabled: StateFlow<Boolean> = _moduleEnabled.asStateFlow()

    internal fun setModuleEnabled(enabled: Boolean) {
        _moduleEnabled.value = enabled
    }
}

/**
 * Implementación del ciclo de vida del módulo de salud.
 *
 * - `onCreate` vincula el almacenamiento aislado al repositorio de historial.
 * - `onEnable` habilita el módulo, refresca permisos y capacidades, inicia actualizaciones
 *   pasivas si está activada la preferencia y lanza la colección de datos en un ámbito
 *   (scope) propio del módulo para persistir la frecuencia cardíaca y la actividad diaria.
 * - `onDisable` deshabilita el módulo, cancela el ámbito, libera los sensores y desvincula
 *   el almacenamiento.
 * - `onDestroy` libera los sensores y cancela el ámbito.
 */
class NexoHealthModule(private val coordinator: NexoHealthCoordinator) : NexoModule {

    private var moduleScope: CoroutineScope? = null

    override suspend fun onCreate(context: ModuleContext) {
        coordinator.historyRepository.bindStorage(context.storage)
    }

    override suspend fun onEnable(context: ModuleContext) {
        coordinator.setModuleEnabled(true)
        refreshPermissionsAndCapabilities()
        startPassiveUpdatesIfEnabled()
        launchDataCollection()
    }

    override suspend fun onDisable(context: ModuleContext) {
        coordinator.setModuleEnabled(false)
        cancelModuleScope()
        coordinator.sensorGateway.stopAll()
        coordinator.historyRepository.unbind()
    }

    override suspend fun onDestroy() {
        coordinator.sensorGateway.stopAll()
        cancelModuleScope()
    }

    private suspend fun refreshPermissionsAndCapabilities() {
        coordinator.permissionProvider.refresh()
        coordinator.sensorGateway.refreshCapabilities()
    }

    private suspend fun startPassiveUpdatesIfEnabled() {
        val preferences = coordinator.historyRepository.preferences.value
        if (preferences.passiveTrackingEnabled) {
            coordinator.sensorGateway.startPassiveUpdates()
        }
    }

    private fun launchDataCollection() {
        // Cada activación crea un ámbito nuevo; se cancela el anterior por si onEnable se repite.
        moduleScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        moduleScope = scope
        scope.launch {
            combine(
                coordinator.sensorGateway.liveHeartRate,
                coordinator.sensorGateway.dailyActivity,
            ) { heartRate, activity ->
                heartRate to activity
            }.collect { pair ->
                persistHealthData(pair.first, pair.second)
            }
        }
    }

    private suspend fun persistHealthData(
        heartRate: HeartRateSnapshot,
        activity: ActivitySnapshot,
    ) {
        try {
            persistHeartRate(heartRate)
            persistActivity(activity)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Se descarta el fallo de una lectura; el siguiente flujo lo reintenta.
        }
    }

    private suspend fun persistHeartRate(snapshot: HeartRateSnapshot) {
        val bpm = snapshot.bpm ?: return
        val timestampMillis = snapshot.timestampMillis ?: return
        if (bpm <= 0) return
        val origin = if (snapshot.origin == DataOrigin.UNAVAILABLE) DataOrigin.SENSOR else snapshot.origin
        coordinator.historyRepository.recordHeartRate(
            HeartRateSample(
                bpm = bpm,
                timestampMillis = timestampMillis,
                origin = origin,
            )
        )
    }

    private suspend fun persistActivity(activity: ActivitySnapshot) {
        if (activity.dateKey.isBlank()) return
        if (activity.steps == null && activity.distanceMeters == null && activity.activeMinutes == null) {
            return
        }
        val existing = coordinator.historyRepository.history.value
            .firstOrNull { it.dateKey == activity.dateKey }
        val horizon = activity.lastUpdatedMillis ?: Long.MAX_VALUE
        val latestHr = coordinator.historyRepository.heartRateHistory.value
            .firstOrNull { it.timestampMillis <= horizon }
        val summary = ActivityCalculator.mergeDailySummary(existing, activity, latestHr)
        coordinator.historyRepository.upsertDailySummary(summary)
    }

    private fun cancelModuleScope() {
        moduleScope?.cancel()
        moduleScope = null
    }
}
