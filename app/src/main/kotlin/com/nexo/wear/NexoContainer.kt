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

    /**
     * Arranque del núcleo. Idempotente respecto a la creación del contenedor.
     *
     * - Observa la preferencia de registro de diagnóstico (sin datos sensibles).
     * - Inicializa el gestor de módulos (carga decisiones persistidas y reconcilia el registro).
     * - Refresca el estado del almacenamiento para el diagnóstico.
     */
    fun start() {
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

        // En esta fase no hay módulos integrados: el gestor debe mostrar el estado vacío.
        // Los módulos futuros se registrarán aquí con `moduleRegistry.register(...)`.
    }
}
