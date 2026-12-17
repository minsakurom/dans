package com.nexo.module.health.data

import android.content.Context
import kotlinx.coroutines.guava.await
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.PassiveListenerCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DeltaDataType
import androidx.health.services.client.data.PassiveListenerConfig
import com.nexo.module.health.domain.ActivityCalculator
import com.nexo.module.health.domain.ActivitySnapshot
import com.nexo.module.health.domain.DataFreshness
import com.nexo.module.health.domain.DataOrigin
import com.nexo.module.health.domain.HealthCapabilities
import com.nexo.module.health.domain.HealthPermissionStateProvider
import com.nexo.module.health.domain.HealthSensorGateway
import com.nexo.module.health.domain.HealthServicesStatus
import com.nexo.module.health.domain.HeartRateSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Adaptador de Health Services para Wear OS (`MeasureClient` y `PassiveMonitoringClient`).
 *
 * - Verifica capacidades reales del reloj antes de suscribirse a un sensor.
 * - Libera todos los callbacks al detener la medición o desactivar el módulo.
 * - Nunca inventa mediciones ni lanza excepciones no controladas si un sensor no está disponible.
 */
class HealthServicesSensorGateway(
    context: Context,
    private val permissionProvider: HealthPermissionStateProvider,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val todayDateKey: () -> String = { LocalDate.now().toString() },
) : HealthSensorGateway {

    private val client = HealthServices.getClient(context.applicationContext)
    private val measureClient = client.measureClient
    private val passiveClient = client.passiveMonitoringClient
    private val mutex = Mutex()

    private val _capabilities = MutableStateFlow(HealthCapabilities())
    override val capabilities: StateFlow<HealthCapabilities> = _capabilities.asStateFlow()

    private val _liveHeartRate = MutableStateFlow(HeartRateSnapshot())
    override val liveHeartRate: StateFlow<HeartRateSnapshot> = _liveHeartRate.asStateFlow()

    private val _dailyActivity = MutableStateFlow(ActivitySnapshot(dateKey = todayDateKey()))
    override val dailyActivity: StateFlow<ActivitySnapshot> = _dailyActivity.asStateFlow()

    private val _serviceStatus = MutableStateFlow(HealthServicesStatus.UNAVAILABLE)
    override val serviceStatus: StateFlow<HealthServicesStatus> = _serviceStatus.asStateFlow()

    private var activeMeasureCallback: MeasureCallback? = null
    private var passiveRegistered = false

    override suspend fun refreshCapabilities() {
        mutex.withLock {
            permissionProvider.refresh()
            val perms = permissionProvider.permissionState.value
            try {
                val measureCaps = measureClient.getCapabilitiesAsync().await()
                val passiveCaps = passiveClient.getCapabilitiesAsync().await()

                val hrSupported = DataType.HEART_RATE_BPM in measureCaps.supportedDataTypesMeasure ||
                    DataType.HEART_RATE_BPM in passiveCaps.supportedDataTypesPassiveMonitoring
                val stepsSupported = DataType.STEPS_DAILY in passiveCaps.supportedDataTypesPassiveMonitoring
                val distanceSupported = DataType.DISTANCE_DAILY in passiveCaps.supportedDataTypesPassiveMonitoring

                val caps = HealthCapabilities(
                    heartRateSupported = hrSupported,
                    stepsDailySupported = stepsSupported,
                    distanceDailySupported = distanceSupported,
                    checked = true,
                )
                _capabilities.value = caps
                _liveHeartRate.value = _liveHeartRate.value.copy(
                    sensorSupported = hrSupported,
                    permissionGranted = perms.bodySensorsGranted,
                )
                _serviceStatus.value = computeServiceStatus(caps, perms.bodySensorsGranted, perms.activityRecognitionGranted)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val caps = HealthCapabilities(checked = true)
                _capabilities.value = caps
                _serviceStatus.value = HealthServicesStatus.UNAVAILABLE
            }
        }
    }

    override suspend fun startHeartRateMeasure() {
        mutex.withLock {
            permissionProvider.refresh()
            val perms = permissionProvider.permissionState.value
            val caps = _capabilities.value
            if (!perms.bodySensorsGranted || !caps.heartRateSupported) {
                _liveHeartRate.value = _liveHeartRate.value.copy(
                    sensorSupported = caps.heartRateSupported,
                    permissionGranted = perms.bodySensorsGranted,
                    isMeasuring = false,
                )
                return
            }
            if (activeMeasureCallback != null) return

            val callback = object : MeasureCallback {
                override fun onAvailabilityChanged(
                    dataType: DeltaDataType<*, *>,
                    availability: Availability,
                ) = Unit

                override fun onDataReceived(data: DataPointContainer) {
                    val latest = data.getData(DataType.HEART_RATE_BPM).lastOrNull() ?: return
                    val bpm = latest.value.roundToInt()
                    if (bpm <= 0) return
                    _liveHeartRate.value = HeartRateSnapshot(
                        bpm = bpm,
                        timestampMillis = nowMillis(),
                        freshness = DataFreshness.LIVE,
                        origin = DataOrigin.SENSOR,
                        sensorSupported = true,
                        permissionGranted = true,
                        isMeasuring = true,
                    )
                }
            }

            try {
                measureClient.registerMeasureCallback(DataType.HEART_RATE_BPM, callback)
                activeMeasureCallback = callback
                _liveHeartRate.value = _liveHeartRate.value.copy(
                    sensorSupported = true,
                    permissionGranted = true,
                    isMeasuring = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                activeMeasureCallback = null
                _liveHeartRate.value = _liveHeartRate.value.copy(isMeasuring = false)
            }
        }
    }

    override suspend fun stopHeartRateMeasure() {
        mutex.withLock {
            stopMeasureLocked()
        }
    }

    override suspend fun startPassiveUpdates() {
        mutex.withLock {
            permissionProvider.refresh()
            val perms = permissionProvider.permissionState.value
            val caps = _capabilities.value
            val types = buildSet {
                if (perms.activityRecognitionGranted && caps.stepsDailySupported) {
                    add(DataType.STEPS_DAILY)
                }
                if (perms.activityRecognitionGranted && caps.distanceDailySupported) {
                    add(DataType.DISTANCE_DAILY)
                }
                if (perms.bodySensorsGranted && caps.heartRateSupported) {
                    add(DataType.HEART_RATE_BPM)
                }
            }
            if (types.isEmpty()) return
            if (passiveRegistered) return

            val config = PassiveListenerConfig.builder()
                .setDataTypes(types)
                .build()

            val callback = object : PassiveListenerCallback {
                override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
                    val stepsPoint = dataPoints.getData(DataType.STEPS_DAILY).lastOrNull()
                    val distancePoint = dataPoints.getData(DataType.DISTANCE_DAILY).lastOrNull()
                    val hrPoint = dataPoints.getData(DataType.HEART_RATE_BPM).lastOrNull()
                    val ts = nowMillis()

                    if (stepsPoint != null || distancePoint != null) {
                        val current = _dailyActivity.value
                        val steps = stepsPoint?.value?.toInt() ?: current.steps
                        val stepsOrigin = if (stepsPoint != null) DataOrigin.SENSOR else current.stepsOrigin
                        val sensorDistance = distancePoint?.value
                        val distance = sensorDistance ?: current.distanceMeters
                        val distanceOrigin = if (sensorDistance != null) DataOrigin.SENSOR else current.distanceOrigin
                        val activeMinutes = steps?.let { ActivityCalculator.estimateActiveMinutes(it) }
                        _dailyActivity.value = ActivitySnapshot(
                            steps = steps,
                            stepsOrigin = stepsOrigin,
                            distanceMeters = distance,
                            distanceOrigin = distanceOrigin,
                            activeMinutes = activeMinutes,
                            activeMinutesOrigin = if (activeMinutes != null) DataOrigin.ESTIMATED else DataOrigin.UNAVAILABLE,
                            freshness = DataFreshness.RECENT,
                            dateKey = todayDateKey(),
                            lastUpdatedMillis = ts,
                        )
                    }

                    if (hrPoint != null) {
                        val bpm = hrPoint.value.roundToInt()
                        if (bpm > 0 && !_liveHeartRate.value.isMeasuring) {
                            _liveHeartRate.value = _liveHeartRate.value.copy(
                                bpm = bpm,
                                timestampMillis = ts,
                                freshness = DataFreshness.RECENT,
                                origin = DataOrigin.SENSOR,
                                sensorSupported = caps.heartRateSupported,
                                permissionGranted = perms.bodySensorsGranted,
                            )
                        }
                    }
                }
            }

            try {
                passiveClient.setPassiveListenerCallback(config, callback)
                passiveRegistered = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                passiveRegistered = false
            }
        }
    }

    override suspend fun stopAll() {
        mutex.withLock {
            stopMeasureLocked()
            if (passiveRegistered) {
                try {
                    passiveClient.clearPassiveListenerCallbackAsync().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Mejor esfuerzo al liberar.
                } finally {
                    passiveRegistered = false
                }
            }
        }
    }

    private suspend fun stopMeasureLocked() {
        val cb = activeMeasureCallback ?: return
        try {
            measureClient.unregisterMeasureCallbackAsync(DataType.HEART_RATE_BPM, cb).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Mejor esfuerzo al liberar el sensor.
        } finally {
            activeMeasureCallback = null
            _liveHeartRate.value = _liveHeartRate.value.copy(isMeasuring = false)
        }
    }

    private fun computeServiceStatus(
        caps: HealthCapabilities,
        bodySensorsGranted: Boolean,
        activityGranted: Boolean,
    ): HealthServicesStatus {
        val anySupported = caps.heartRateSupported || caps.stepsDailySupported || caps.distanceDailySupported
        if (!anySupported) return HealthServicesStatus.UNAVAILABLE
        val anyPermitted = (caps.heartRateSupported && bodySensorsGranted) ||
            ((caps.stepsDailySupported || caps.distanceDailySupported) && activityGranted)
        if (!anyPermitted) return HealthServicesStatus.PERMISSION_REQUIRED
        val allPermitted = (!caps.heartRateSupported || bodySensorsGranted) &&
            ((!caps.stepsDailySupported && !caps.distanceDailySupported) || activityGranted)
        return if (allPermitted) HealthServicesStatus.AVAILABLE else HealthServicesStatus.PARTIAL
    }
}
