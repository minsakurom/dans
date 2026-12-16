package com.nexo.core.diagnostics

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.AppInfo
import com.nexo.core.contracts.diagnostics.AppInfoProvider
import com.nexo.core.contracts.diagnostics.ConnectivityMonitor
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.contracts.diagnostics.ErrorLogReader
import com.nexo.core.contracts.diagnostics.ErrorRecord
import com.nexo.core.contracts.diagnostics.NetworkTransport
import com.nexo.core.contracts.diagnostics.ServiceState
import com.nexo.core.contracts.diagnostics.StorageStatus
import com.nexo.core.contracts.diagnostics.StorageStatusProvider
import com.nexo.core.contracts.module.ModuleCatalog
import com.nexo.core.contracts.module.ModuleManager
import com.nexo.core.contracts.module.ModuleManagerState
import com.nexo.core.contracts.module.ModuleRegistry
import com.nexo.core.contracts.module.ModuleRegistrySnapshot
import com.nexo.core.contracts.time.TimeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultDiagnosticsServiceTest {

    private class FakeStorage(initial: StorageStatus) : StorageStatusProvider {
        val mutable = MutableStateFlow(initial)
        override val status: StateFlow<StorageStatus> = mutable
        var refreshCount = 0
        override suspend fun refresh() {
            refreshCount++
        }
    }

    private class FakeConnectivity : ConnectivityMonitor {
        val mutable = MutableStateFlow(ConnectivityState())
        override val state: StateFlow<ConnectivityState> = mutable
        var refreshCount = 0
        override fun refresh() {
            refreshCount++
        }
    }

    private class FakeManager : ModuleManager {
        val mutable = MutableStateFlow(ModuleManagerState(initialized = true))
        override val state: StateFlow<ModuleManagerState> = mutable
        override suspend fun initialize() = Unit
        override suspend fun refresh() = Unit
        override suspend fun setEnabled(moduleId: String, enabled: Boolean) =
            com.nexo.core.contracts.module.ModuleOperationResult.Success
    }

    private class FakeRegistry : ModuleRegistry {
        override val snapshot: StateFlow<ModuleRegistrySnapshot> = MutableStateFlow(ModuleRegistrySnapshot())
        override fun register(entry: com.nexo.core.contracts.module.ModuleEntry) =
            com.nexo.core.contracts.module.ModuleRegistrationResult.Registered
        override fun unregister(moduleId: String) = false
        override fun entry(moduleId: String): com.nexo.core.contracts.module.ModuleEntry? = null
    }

    private class FakeCatalog : ModuleCatalog {
        override val modules: StateFlow<List<com.nexo.core.contracts.module.AvailableModule>> =
            MutableStateFlow(emptyList())
    }

    private class FakeErrors : ErrorLogReader {
        val mutable = MutableStateFlow<List<ErrorRecord>>(emptyList())
        override val errors: StateFlow<List<ErrorRecord>> = mutable
    }

    private val appInfo = AppInfo(
        appName = "NEXO",
        packageName = "com.nexo.wear",
        versionName = "1.0.0",
        versionCode = 1,
        debuggable = true,
        coreVersion = NexoCore.VERSION,
        moduleApiVersion = NexoCore.MODULE_API_VERSION,
    )

    private val appInfoProvider = object : AppInfoProvider {
        override val appInfo: AppInfo = this@DefaultDiagnosticsServiceTest.appInfo
    }

    @Test
    fun `estado inicial con nucleo y almacenamiento operativos`() = runTest {
        val storage = FakeStorage(StorageStatus(readable = true, dataFilePresent = true, dataFileBytes = 128))
        val connectivity = FakeConnectivity()
        val service = DefaultDiagnosticsService(
            appInfoProvider = appInfoProvider,
            storageStatusProvider = storage,
            moduleManager = FakeManager(),
            moduleRegistry = FakeRegistry(),
            moduleCatalog = FakeCatalog(),
            errorLog = FakeErrors(),
            connectivityMonitor = connectivity,
            timeProvider = TimeProvider { 42_000L },
            scope = backgroundScope,
        )

        val snapshot = service.snapshot.value
        assertEquals(42_000L, snapshot.generatedAtEpochMillis)
        assertEquals(DiagnosticStatus.OK, snapshot.overallStatus)
        assertEquals(DiagnosticStatus.OK, snapshot.core.status)
        assertEquals(DiagnosticStatus.OK, snapshot.storage.status)
        assertEquals(DiagnosticStatus.OK, snapshot.registry.status)
        assertEquals(appInfo, snapshot.appInfo)
        assertEquals(0, snapshot.installedModuleCount)

        val planned = snapshot.services.filter { it.state == ServiceState.PLANNED }.map { it.id }
        assertTrue(planned.containsAll(listOf(
            "updates", "phone_relay", "wear_data_layer", "web_desktop",
            "external_services", "cloud_sync", "module_catalog", "ai_agent", "private_distribution",
        )))
        // La conectividad no operativa no degrada el estado global: NEXO funciona sin conexión.
        assertEquals(ServiceState.UNAVAILABLE, snapshot.services.first { it.id == "connectivity" }.state)
    }

    @Test
    fun `refresh relee almacenamiento y conectividad`() = runTest {
        val storage = FakeStorage(StorageStatus(readable = true))
        val connectivity = FakeConnectivity()
        val service = DefaultDiagnosticsService(
            appInfoProvider = appInfoProvider,
            storageStatusProvider = storage,
            moduleManager = FakeManager(),
            moduleRegistry = FakeRegistry(),
            moduleCatalog = FakeCatalog(),
            errorLog = FakeErrors(),
            connectivityMonitor = connectivity,
            scope = backgroundScope,
        )

        connectivity.mutable.value = ConnectivityState(
            isConnected = true,
            isInternetValidated = true,
            transport = NetworkTransport.WIFI,
        )
        service.refresh()

        assertEquals(1, storage.refreshCount)
        assertEquals(1, connectivity.refreshCount)
        val snapshot = service.snapshot.value
        assertEquals(ServiceState.OPERATIONAL, snapshot.services.first { it.id == "connectivity" }.state)
        assertTrue(snapshot.connectivity.isConnected)
    }

    @Test
    fun `almacenamiento ilegible produce estado ERROR global`() = runTest {
        val storage = FakeStorage(StorageStatus(readable = false))
        val service = DefaultDiagnosticsService(
            appInfoProvider = appInfoProvider,
            storageStatusProvider = storage,
            moduleManager = FakeManager(),
            moduleRegistry = FakeRegistry(),
            moduleCatalog = FakeCatalog(),
            errorLog = FakeErrors(),
            connectivityMonitor = FakeConnectivity(),
            scope = backgroundScope,
        )

        val snapshot = service.snapshot.value
        assertEquals(DiagnosticStatus.ERROR, snapshot.storage.status)
        assertEquals(DiagnosticStatus.ERROR, snapshot.overallStatus)
        assertEquals(ServiceState.DEGRADED, snapshot.services.first { it.id == "storage" }.state)
    }

    @Test
    fun `modulos con fallos o gestor sin inicializar producen aviso`() = runTest {
        val manager = FakeManager()
        val errors = FakeErrors()
        val service = DefaultDiagnosticsService(
            appInfoProvider = appInfoProvider,
            storageStatusProvider = FakeStorage(StorageStatus()),
            moduleManager = manager,
            moduleRegistry = FakeRegistry(),
            moduleCatalog = FakeCatalog(),
            errorLog = errors,
            connectivityMonitor = FakeConnectivity(),
            scope = backgroundScope,
        )

        manager.mutable.value = ModuleManagerState(initialized = false)
        service.refresh()
        assertEquals(DiagnosticStatus.WARNING, service.snapshot.value.registry.status)
        assertEquals(DiagnosticStatus.WARNING, service.snapshot.value.overallStatus)

        manager.mutable.value = ModuleManagerState(
            initialized = true,
            modules = listOf(
                com.nexo.core.contracts.module.ModuleInfo(
                    descriptor = com.nexo.core.contracts.module.ModuleDescriptor(
                        id = "nexo.roto",
                        name = "Roto",
                        version = com.nexo.core.contracts.version.SemanticVersion(1, 0, 0),
                        description = "desc",
                        author = "NEXO",
                    ),
                    origin = com.nexo.core.contracts.module.ModuleOrigin.BUILT_IN,
                    state = com.nexo.core.contracts.module.ModuleRuntimeState.FAILED,
                    lastError = "fallo",
                ),
            ),
        )
        errors.mutable.value = listOf(ErrorRecord(1L, "ModuleManager", "MODULE_ENABLE_FAILED", "fallo"))
        service.refresh()

        val snapshot = service.snapshot.value
        assertEquals(DiagnosticStatus.WARNING, snapshot.registry.status)
        assertEquals(1, snapshot.installedModuleCount)
        assertEquals(1, snapshot.errors.size)
        assertFalse(snapshot.registry.summary.contains("sin módulos"))
    }
}
