package com.nexo.module.health

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.module.ModuleDescriptor
import com.nexo.core.contracts.module.ModuleEnablement
import com.nexo.core.contracts.module.ModuleEnablementStore
import com.nexo.core.contracts.module.ModuleEntry
import com.nexo.core.contracts.module.ModuleOperationResult
import com.nexo.core.contracts.module.ModuleRegistrationResult
import com.nexo.core.contracts.module.ModuleScopedStorage
import com.nexo.core.contracts.module.ModuleScopedStorageFactory
import com.nexo.core.contracts.module.NexoModule
import com.nexo.core.contracts.version.SemanticVersion
import com.nexo.core.kernel.DefaultModuleManager
import com.nexo.core.kernel.DefaultModuleRegistry
import com.nexo.core.kernel.InMemoryErrorLog
import com.nexo.module.health.data.HealthLocalRepository
import com.nexo.module.health.domain.ActivitySnapshot
import com.nexo.module.health.domain.DataFreshness
import com.nexo.module.health.domain.DataOrigin
import com.nexo.module.health.domain.HealthCapabilities
import com.nexo.module.health.domain.HealthPermissionState
import com.nexo.module.health.domain.HealthPermissionStateProvider
import com.nexo.module.health.domain.HealthSensorGateway
import com.nexo.module.health.domain.HealthServicesStatus
import com.nexo.module.health.domain.HeartRateSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de integración del módulo `nexo.health` con el registro y gestor oficial de NEXO.
 */
class NexoHealthIntegrationTest {

    @Test
    fun `el descriptor de Nexo Health es valido y se registra en el nucleo`() {
        val registry = DefaultModuleRegistry()
        val result = registry.register(
            ModuleEntry(
                descriptor = NexoHealthDescriptor.descriptor,
                factory = { NexoHealthModule(createCoordinator().first) },
            ),
        )
        assertEquals(ModuleRegistrationResult.Registered, result)
        assertEquals(1, registry.snapshot.value.count)
        assertEquals("nexo.health", registry.snapshot.value.modules.first().descriptor.id)
    }

    @Test
    fun `activar y desactivar Nexo Health detiene sensores y no afecta a otros modulos`() = runTest {
        val (coordinator, fakeGateway) = createCoordinator()
        val registry = DefaultModuleRegistry()
        val otherEnabled = MutableStateFlow(false)

        registry.register(
            ModuleEntry(
                descriptor = NexoHealthDescriptor.descriptor,
                factory = { NexoHealthModule(coordinator) },
            ),
        )
        registry.register(
            ModuleEntry(
                descriptor = ModuleDescriptor(
                    id = "nexo.test.peer",
                    name = "Peer",
                    version = SemanticVersion(1, 0, 0),
                    description = "Modulo de prueba aislado",
                    author = "NEXO",
                    enabledByDefault = true,
                ),
                factory = {
                    object : NexoModule {
                        override suspend fun onEnable(context: com.nexo.core.contracts.module.ModuleContext) {
                            otherEnabled.value = true
                        }
                        override suspend fun onDisable(context: com.nexo.core.contracts.module.ModuleContext) {
                            otherEnabled.value = false
                        }
                    }
                },
            ),
        )

        val manager = DefaultModuleManager(
            registry = registry,
            enablementStore = FakeEnablementStore(),
            errorReporter = InMemoryErrorLog(),
            storageFactory = FakeStorageFactory(),
            hostVersion = NexoCore.VERSION,
            hostApiVersion = NexoCore.MODULE_API_VERSION,
        )

        manager.initialize()
        assertTrue(coordinator.moduleEnabled.value)
        assertTrue(otherEnabled.value)
        assertTrue(fakeGateway.passiveStarted)

        val disableResult = manager.setEnabled("nexo.health", false)
        assertEquals(ModuleOperationResult.Success, disableResult)
        assertFalse(coordinator.moduleEnabled.value)
        assertTrue(fakeGateway.stoppedAll)
        // El otro módulo del núcleo sigue activo y sin alteraciones.
        assertTrue(otherEnabled.value)

        // Eliminación del módulo del registro + refresh limpia el estado sin errores.
        assertTrue(registry.unregister("nexo.health"))
        manager.refresh()
        assertEquals(1, manager.state.value.modules.size)
        assertEquals("nexo.test.peer", manager.state.value.modules.first().id)
    }

    private fun createCoordinator(): Pair<NexoHealthCoordinator, FakeHealthSensorGateway> {
        val gateway = FakeHealthSensorGateway()
        val perms = FakePermissionProvider(HealthPermissionState(bodySensorsGranted = true, activityRecognitionGranted = true))
        val repo = HealthLocalRepository()
        return NexoHealthCoordinator(gateway, repo, perms) to gateway
    }
}

internal class FakeHealthSensorGateway : HealthSensorGateway {
    private val _capabilities = MutableStateFlow(
        HealthCapabilities(heartRateSupported = true, stepsDailySupported = true, distanceDailySupported = true, checked = true),
    )
    override val capabilities: StateFlow<HealthCapabilities> = _capabilities.asStateFlow()

    private val _liveHeartRate = MutableStateFlow(HeartRateSnapshot())
    override val liveHeartRate: StateFlow<HeartRateSnapshot> = _liveHeartRate.asStateFlow()

    private val _dailyActivity = MutableStateFlow(ActivitySnapshot())
    override val dailyActivity: StateFlow<ActivitySnapshot> = _dailyActivity.asStateFlow()

    private val _serviceStatus = MutableStateFlow(HealthServicesStatus.AVAILABLE)
    override val serviceStatus: StateFlow<HealthServicesStatus> = _serviceStatus.asStateFlow()

    var passiveStarted = false
    var measureStarted = false
    var stoppedAll = false

    override suspend fun refreshCapabilities() = Unit

    override suspend fun startHeartRateMeasure() {
        measureStarted = true
        _liveHeartRate.value = _liveHeartRate.value.copy(
            bpm = 72,
            timestampMillis = 1_700_000_000_000L,
            freshness = DataFreshness.LIVE,
            origin = DataOrigin.SENSOR,
            sensorSupported = true,
            permissionGranted = true,
            isMeasuring = true,
        )
    }

    override suspend fun stopHeartRateMeasure() {
        measureStarted = false
        _liveHeartRate.value = _liveHeartRate.value.copy(isMeasuring = false)
    }

    override suspend fun startPassiveUpdates() {
        passiveStarted = true
    }

    override suspend fun stopAll() {
        stoppedAll = true
        passiveStarted = false
        measureStarted = false
        _liveHeartRate.value = _liveHeartRate.value.copy(isMeasuring = false)
    }

    fun emitTestStatus(status: HealthServicesStatus) {
        _serviceStatus.value = status
    }
}

internal class FakePermissionProvider(
    initial: HealthPermissionState = HealthPermissionState(),
) : HealthPermissionStateProvider {
    private val _permissionState = MutableStateFlow(initial)
    override val permissionState: StateFlow<HealthPermissionState> = _permissionState.asStateFlow()
    override fun refresh() = Unit
}

internal class FakeEnablementStore : ModuleEnablementStore {
    private val state = MutableStateFlow(ModuleEnablement())
    override val enablement: Flow<ModuleEnablement> = state

    override suspend fun setDecision(moduleId: String, enabled: Boolean) {
        state.value = if (enabled) {
            ModuleEnablement(
                explicitlyEnabledIds = state.value.explicitlyEnabledIds + moduleId,
                explicitlyDisabledIds = state.value.explicitlyDisabledIds - moduleId,
            )
        } else {
            ModuleEnablement(
                explicitlyEnabledIds = state.value.explicitlyEnabledIds - moduleId,
                explicitlyDisabledIds = state.value.explicitlyDisabledIds + moduleId,
            )
        }
    }
}

internal class FakeStorageFactory : ModuleScopedStorageFactory {
    private val stores = mutableMapOf<String, FakeScopedStorage>()
    override fun forModule(moduleId: String): ModuleScopedStorage =
        stores.getOrPut(moduleId) { FakeScopedStorage() }
}

internal class FakeScopedStorage : ModuleScopedStorage {
    private val map = MutableStateFlow<Map<String, String>>(emptyMap())

    override suspend fun getString(key: String): String? = map.value[key]

    override suspend fun putString(key: String, value: String) {
        map.value = map.value + (key to value)
    }

    override suspend fun remove(key: String) {
        map.value = map.value - key
    }

    override fun observe(): Flow<Map<String, String>> = map.map { it }
}
