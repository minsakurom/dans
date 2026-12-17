package com.nexo.module.health

import com.nexo.module.health.data.HealthLocalRepository
import com.nexo.module.health.domain.ActivityCalculator
import com.nexo.module.health.domain.ActivitySnapshot
import com.nexo.module.health.domain.DailyHealthSummary
import com.nexo.module.health.domain.DataFreshness
import com.nexo.module.health.domain.DataOrigin
import com.nexo.module.health.domain.HealthInsightsEngine
import com.nexo.module.health.domain.HealthModulePreferences
import com.nexo.module.health.domain.HealthPermissionState
import com.nexo.module.health.domain.HealthReminderConfig
import com.nexo.module.health.domain.HealthServicesStatus
import com.nexo.module.health.domain.HeartRateSample
import com.nexo.module.health.domain.InsightCategory
import com.nexo.module.health.ui.HealthViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NexoHealthUnitTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `repositorio local persiste historial y borra datos completos`() = runTest {
        val storage = FakeScopedStorage()
        val repo1 = HealthLocalRepository()
        repo1.bindStorage(storage)

        // Datos de prueba claramente identificados para validar serialización.
        repo1.recordHeartRate(HeartRateSample(bpm = 68, timestampMillis = 1000L, origin = DataOrigin.SENSOR))
        repo1.upsertDailySummary(
            DailyHealthSummary(
                dateKey = "2026-12-15",
                steps = 4200,
                stepsOrigin = DataOrigin.SENSOR,
                distanceMeters = 3024.0,
                distanceOrigin = DataOrigin.ESTIMATED,
                activeMinutes = 42,
                lastHeartRateBpm = 68,
                lastHeartRateTimestampMillis = 1000L,
            ),
        )
        repo1.updatePreferences {
            it.copy(
                passiveTrackingEnabled = false,
                reminder = HealthReminderConfig(enabled = true, intervalMinutes = 90),
            )
        }

        val repo2 = HealthLocalRepository()
        repo2.bindStorage(storage)
        assertEquals(1, repo2.heartRateHistory.value.size)
        assertEquals(68, repo2.heartRateHistory.value.first().bpm)
        assertEquals(4200, repo2.history.value.first().steps)
        assertFalse(repo2.preferences.value.passiveTrackingEnabled)
        assertTrue(repo2.preferences.value.reminder.enabled)
        assertEquals(90, repo2.preferences.value.reminder.intervalMinutes)

        repo2.clearAllData()
        assertTrue(repo2.heartRateHistory.value.isEmpty())
        assertTrue(repo2.history.value.isEmpty())
        assertTrue(repo2.preferences.value.passiveTrackingEnabled)
    }

    @Test
    fun `mergeDailySummary evita doble conteo de pasos en el mismo dia`() {
        val existing = DailyHealthSummary(
            dateKey = "2026-12-16",
            steps = 3000,
            stepsOrigin = DataOrigin.SENSOR,
            distanceMeters = 2100.0,
            distanceOrigin = DataOrigin.SENSOR,
            activeMinutes = 30,
        )
        val newSnapshot = ActivitySnapshot(
            steps = 3500,
            stepsOrigin = DataOrigin.SENSOR,
            distanceMeters = 2450.0,
            distanceOrigin = DataOrigin.SENSOR,
            activeMinutes = 35,
            freshness = DataFreshness.LIVE,
            dateKey = "2026-12-16",
        )
        val merged = ActivityCalculator.mergeDailySummary(existing, newSnapshot, latestHr = null)
        assertEquals(3500, merged.steps)
        assertEquals(2450.0, merged.distanceMeters ?: 0.0, 0.01)
    }

    @Test
    fun `insights genera analisis descriptivo no medico y gestiona estado vacio`() {
        val emptyInsights = HealthInsightsEngine.generate(
            today = ActivitySnapshot(),
            history = emptyList(),
            preferences = HealthModulePreferences(),
        )
        assertTrue(emptyInsights.any { it.category == InsightCategory.NOTICE })

        val history = listOf(
            DailyHealthSummary("2026-12-16", steps = 6000),
            DailyHealthSummary("2026-12-15", steps = 5500),
            DailyHealthSummary("2026-12-14", steps = 5000),
            DailyHealthSummary("2026-12-13", steps = 3000),
            DailyHealthSummary("2026-12-12", steps = 3200),
        )
        val richInsights = HealthInsightsEngine.generate(
            today = ActivitySnapshot(steps = 6000, activeMinutes = 60, dateKey = "2026-12-16"),
            history = history,
            preferences = HealthModulePreferences(reminder = HealthReminderConfig(enabled = true, intervalMinutes = 60)),
        )
        assertTrue(richInsights.any { it.category == InsightCategory.COMPARISON })
        assertTrue(richInsights.any { it.category == InsightCategory.TREND })
        assertTrue(richInsights.any { it.category == InsightCategory.REMINDER })
    }

    @Test
    fun `viewModel gestiona modulo desactivado y permisos denegados sin datos ficticios`() = runTest {
        val gateway = FakeHealthSensorGateway().apply {
            emitTestStatus(HealthServicesStatus.PERMISSION_REQUIRED)
        }
        val perms = FakePermissionProvider(HealthPermissionState(bodySensorsGranted = false, activityRecognitionGranted = false))
        val repo = HealthLocalRepository()
        val enabled = MutableStateFlow(false)

        val vm = HealthViewModel(gateway, repo, perms, enabled)
        assertEquals(HealthServicesStatus.MODULE_DISABLED, vm.uiState.value.serviceStatus)
        assertNull(vm.uiState.value.heartRate.bpm)
        assertNull(vm.uiState.value.activity.steps)

        // Si el módulo está desactivado, iniciar medición no activa sensores.
        vm.startHeartRateMeasure()
        assertFalse(gateway.measureStarted)
        assertEquals("Activa Nexo Health para medir la frecuencia cardíaca.", vm.uiState.value.feedback)

        // Al activar el módulo con permisos concedidos, sí puede medir.
        enabled.value = true
        vm.startHeartRateMeasure()
        assertTrue(gateway.measureStarted)
        assertEquals(72, vm.uiState.value.heartRate.bpm)
    }
}
