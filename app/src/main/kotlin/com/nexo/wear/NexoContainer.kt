package com.nexo.wear

import android.content.Context
import com.nexo.core.contracts.diagnostics.AppInfoProvider
import com.nexo.core.contracts.diagnostics.ConnectivityMonitor
import com.nexo.core.contracts.diagnostics.DiagnosticsService
import com.nexo.core.contracts.diagnostics.ErrorLogReader
import com.nexo.core.contracts.diagnostics.ErrorReporter
import com.nexo.core.contracts.diagnostics.StorageStatusProvider
import com.nexo.core.contracts.module.ModuleCatalog
import com.nexo.core.contracts.module.ModuleEnablementStore
import com.nexo.core.contracts.module.ModuleEntry
import com.nexo.core.contracts.module.ModuleManager
import com.nexo.core.contracts.module.ModuleRegistry
import com.nexo.core.contracts.module.ModuleScopedStorageFactory
import com.nexo.core.contracts.settings.SettingsRepository
import com.nexo.core.contracts.time.TimeProvider
import com.nexo.core.diagnostics.AndroidAppInfoProvider
import com.nexo.core.diagnostics.AndroidConnectivityMonitor
import com.nexo.core.diagnostics.DefaultDiagnosticsService
import com.nexo.core.kernel.DefaultModuleManager
import com.nexo.core.kernel.DefaultModuleRegistry
import com.nexo.core.kernel.EmptyModuleCatalog
import com.nexo.core.kernel.InMemoryErrorLog
import com.nexo.core.storage.NexoLocalStorage
import com.nexo.core.sync.RemoteModuleSummary
import com.nexo.core.sync.WatchSnapshot
import com.nexo.core.contracts.module.ModuleOperationResult
import com.nexo.module.health.NexoHealthCoordinator
import com.nexo.module.health.NexoHealthDescriptor
import com.nexo.module.health.NexoHealthModule
import com.nexo.module.health.data.AndroidHealthPermissionProvider
import com.nexo.module.health.data.HealthLocalRepository
import com.nexo.module.health.data.HealthServicesSensorGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Contenedor de dependencias manual de NEXO (sin Hilt/Koin).
 *
 * Grafo de dependencias, de abajo hacia arriba:
 *
 * ```
 * DataStore ─┬─ SettingsRepository
 *            ├─ ModuleEnablementStore
 *            ├─ ModuleScopedStorageFactory
 *            └─ StorageStatusProvider
 *
 * ErrorLog ─── ModuleRegistry ── ModuleManager
 * ConnectivityMonitor / AppInfoProvider / ModuleCatalog ── DiagnosticsService
 * ```
 *
 * El núcleo no depende de las features. Las features solo conocen contratos y el sistema de diseño;
 * `:app` es el único módulo que conoce todas las implementaciones y las conecta.
 */
class NexoContainer(context: Context) {

    private val appContext: Context = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var diagnosticsLoggingEnabled: Boolean = true

    val timeProvider: TimeProvider = TimeProvider.SYSTEM

    private val localStorage = NexoLocalStorage(appContext, applicationScope)

    val errorLog = InMemoryErrorLog(
        timeProvider = timeProvider,
        recordingEnabled = { diagnosticsLoggingEnabled },
    )
    val errorReporter: ErrorReporter = errorLog
    val errorLogReader: ErrorLogReader = errorLog

    val settingsRepository: SettingsRepository = localStorage.settingsRepository
    private val moduleEnablementStore: ModuleEnablementStore = localStorage.moduleEnablementStore
    private val moduleScopedStorageFactory: ModuleScopedStorageFactory =
        localStorage.moduleScopedStorageFactory

    val storageStatusProvider: StorageStatusProvider = localStorage.storageStatusProvider
    val connectivityMonitor: ConnectivityMonitor = AndroidConnectivityMonitor(appContext)
    val appInfoProvider: AppInfoProvider = AndroidAppInfoProvider(appContext)

    val moduleRegistry: ModuleRegistry = DefaultModuleRegistry(errorReporter)
    val moduleCatalog: ModuleCatalog = EmptyModuleCatalog()

    private val healthPermissionProvider = AndroidHealthPermissionProvider(appContext)
    val healthCoordinator: NexoHealthCoordinator = NexoHealthCoordinator(
        sensorGateway = HealthServicesSensorGateway(
            context = appContext,
            permissionProvider = healthPermissionProvider,
        ),
        historyRepository = HealthLocalRepository(),
        permissionProvider = healthPermissionProvider,
    )
    val moduleManager: ModuleManager = DefaultModuleManager(
        registry = moduleRegistry,
        enablementStore = moduleEnablementStore,
        errorReporter = errorReporter,
        storageFactory = moduleScopedStorageFactory,
        hostVersion = com.nexo.core.contracts.core.NexoCore.VERSION,
        hostApiVersion = com.nexo.core.contracts.core.NexoCore.MODULE_API_VERSION,
    )

    val diagnosticsService: DiagnosticsService = DefaultDiagnosticsService(
        appInfoProvider = appInfoProvider,
        storageStatusProvider = storageStatusProvider,
        moduleManager = moduleManager,
        moduleRegistry = moduleRegistry,
        moduleCatalog = moduleCatalog,
        errorLog = errorLogReader,
        connectivityMonitor = connectivityMonitor,
        timeProvider = timeProvider,
        scope = applicationScope,
    )

    /** Read-only, privacy-filtered state used by the paired phone companion. */
    fun createWatchSnapshot(): WatchSnapshot? {
        val state = moduleManager.state.value
        if (!state.initialized) return null
        val appInfo = appInfoProvider.appInfo
        val summaries = state.modules.map { module ->
            val descriptor = module.descriptor
            RemoteModuleSummary(
                id = descriptor.id,
                name = descriptor.name,
                version = descriptor.version.toString(),
                description = descriptor.description.take(300),
                origin = module.origin.name,
                capabilities = descriptor.capabilities.map { it.id }.take(32),
                enabled = module.isEnabled,
                compatible = appInfo.moduleApiVersion.supports(descriptor.apiVersion) &&
                    (descriptor.minCoreVersion?.let { appInfo.coreVersion >= it } ?: true),
                status = module.state.name.lowercase(),
            )
        }
        return WatchSnapshot(
            capturedAtEpochMillis = timeProvider.nowEpochMillis(),
            appVersion = appInfo.versionName,
            coreVersion = appInfo.coreVersion.toString(),
            moduleApiVersion = appInfo.moduleApiVersion.toString(),
            modules = summaries,
        )
    }

    /** Apply a user-requested module change only while the paired phone has a live RPC. */
    suspend fun setWatchModuleEnabled(moduleId: String, enabled: Boolean): Boolean =
        when (moduleManager.setEnabled(moduleId, enabled)) {
            ModuleOperationResult.Success, ModuleOperationResult.NoChange -> true
            ModuleOperationResult.ModuleNotFound, is ModuleOperationResult.Failure -> false
        }

    /**
     * Arranque del núcleo. Idempotente respecto a la creación del contenedor.
     *
     * - Observa la preferencia de registro de diagnóstico (sin datos sensibles).
     * - Inicializa el gestor de módulos (carga decisiones persistidas y reconcilia el registro).
     * - Refresca el estado del almacenamiento para el diagnóstico.
     */
    fun start() {
        // Registrar módulos incluidos en esta entrega antes de inicializar el gestor.
        moduleRegistry.register(
            ModuleEntry(
                descriptor = NexoHealthDescriptor.descriptor,
                factory = { NexoHealthModule(healthCoordinator) },
            ),
        )

        applicationScope.launch {
            settingsRepository.settings
                .catch { error ->
                    if (error is IOException) emit(com.nexo.core.contracts.settings.NexoSettings())
                    else throw error
                }
                .collect { settings ->
                    diagnosticsLoggingEnabled = settings.diagnosticsLoggingEnabled
                }
        }

        applicationScope.launch {
            try {
                moduleManager.initialize()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorReporter.report(
                    source = "NexoContainer",
                    code = "KERNEL_INIT_FAILED",
                    message = "No se pudo inicializar el gestor de módulos: ${e.message?.take(160) ?: "error desconocido"}",
                )
            }
        }

        applicationScope.launch {
            try {
                localStorage.storageStatusProvider.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // El diagnóstico mostrará el almacenamiento como no legible.
            }
        }

        // Nexo Health se registra arriba antes de inicializar `moduleManager`.
    }
}
