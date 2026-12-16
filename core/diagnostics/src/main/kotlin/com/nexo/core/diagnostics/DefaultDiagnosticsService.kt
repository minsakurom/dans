package com.nexo.core.diagnostics

import com.nexo.core.contracts.core.NexoCore
import com.nexo.core.contracts.diagnostics.AppInfoProvider
import com.nexo.core.contracts.diagnostics.ConnectivityMonitor
import com.nexo.core.contracts.diagnostics.DiagnosticDetail
import com.nexo.core.contracts.diagnostics.DiagnosticItem
import com.nexo.core.contracts.diagnostics.DiagnosticStatus
import com.nexo.core.contracts.diagnostics.DiagnosticsService
import com.nexo.core.contracts.diagnostics.DiagnosticsSnapshot
import com.nexo.core.contracts.diagnostics.ErrorLogReader
import com.nexo.core.contracts.diagnostics.ServiceDiagnostic
import com.nexo.core.contracts.diagnostics.ServiceState
import com.nexo.core.contracts.diagnostics.StorageStatusProvider
import com.nexo.core.contracts.module.ModuleCatalog
import com.nexo.core.contracts.module.ModuleManager
import com.nexo.core.contracts.module.ModuleRegistry
import com.nexo.core.contracts.time.TimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Servicio de diagnóstico de NEXO.
 *
 * Construye una fotografía (`DiagnosticsSnapshot`) a partir de fuentes reales: información de la
 * app, almacenamiento, registro y gestor de módulos, catálogo, registro de errores y conectividad.
 *
 * - El estado se recalcula cuando cambia cualquiera de las fuentes observadas y bajo demanda con
 *   [refresh] (que además relee el almacenamiento y la conectividad).
 * - Todos los cálculos son ligeros y no bloquean: no hay E/S en el constructor salvo la lectura
 *   en memoria de los `StateFlow`.
 */
class DefaultDiagnosticsService(
    private val appInfoProvider: AppInfoProvider,
    private val storageStatusProvider: StorageStatusProvider,
    private val moduleManager: ModuleManager,
    private val moduleRegistry: ModuleRegistry,
    private val moduleCatalog: ModuleCatalog,
    private val errorLog: ErrorLogReader,
    private val connectivityMonitor: ConnectivityMonitor,
    private val timeProvider: TimeProvider = TimeProvider.SYSTEM,
    scope: CoroutineScope,
) : DiagnosticsService {

    private val _snapshot = MutableStateFlow(buildSnapshot())
    override val snapshot: StateFlow<DiagnosticsSnapshot> = _snapshot.asStateFlow()

    init {
        val sources: List<Flow<Any?>> = listOf(
            moduleManager.state,
            moduleRegistry.snapshot,
            moduleCatalog.modules,
            errorLog.errors,
            connectivityMonitor.state,
            storageStatusProvider.status,
        )
        sources.forEach { source ->
            scope.launch {
                source.collect { publish() }
            }
        }
    }

    override suspend fun refresh() {
        storageStatusProvider.refresh()
        connectivityMonitor.refresh()
        publish()
    }

    private fun publish() {
        _snapshot.value = buildSnapshot()
    }

    private fun buildSnapshot(): DiagnosticsSnapshot {
        val appInfo = appInfoProvider.appInfo
        val managerState = moduleManager.state.value
        val registrySnapshot = moduleRegistry.snapshot.value
        val catalog = moduleCatalog.modules.value
        val storage = storageStatusProvider.status.value
        val connectivity = connectivityMonitor.state.value
        val errors = errorLog.errors.value

        val coreItem = DiagnosticItem(
            id = "core",
            title = "Núcleo",
            status = DiagnosticStatus.OK,
            summary = "Núcleo ${NexoCore.NAME} ${appInfo.coreVersion} operativo",
            details = listOf(
                DiagnosticDetail("Versión del núcleo", appInfo.coreVersion.toString()),
                DiagnosticDetail("API de módulos", appInfo.moduleApiVersion.toString()),
                DiagnosticDetail("Aplicación", "${appInfo.versionName} (${appInfo.versionCode})"),
                DiagnosticDetail("Compilación", if (appInfo.debuggable) "Debug" else "Release"),
            ),
        )

        val storageItem = DiagnosticItem(
            id = "storage",
            title = "Almacenamiento",
            status = if (storage.readable) DiagnosticStatus.OK else DiagnosticStatus.ERROR,
            summary = if (storage.readable) {
                "Almacenamiento local disponible"
            } else {
                "No se pudo leer el almacenamiento local"
            },
            details = listOf(
                DiagnosticDetail("Archivo de datos", if (storage.dataFilePresent) "Presente" else "Aún no creado"),
                DiagnosticDetail("Tamaño", "${storage.dataFileBytes} bytes"),
                DiagnosticDetail("Decisiones guardadas", storage.persistedDecisionCount.toString()),
                DiagnosticDetail("Esquema", "v${storage.schemaVersion}"),
            ),
        )

        val registryStatus = when {
            !managerState.initialized -> DiagnosticStatus.WARNING
            managerState.failedCount > 0 -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.OK
        }
        val registrySummary = when {
            !managerState.initialized -> "Gestor de módulos pendiente de inicializar"
            managerState.failedCount > 0 -> "${managerState.failedCount} módulo(s) con fallos"
            managerState.installedCount == 0 -> "Registro operativo, sin módulos instalados"
            else -> "Registro operativo"
        }
        val registryItem = DiagnosticItem(
            id = "registry",
            title = "Registro de módulos",
            status = registryStatus,
            summary = registrySummary,
            details = listOf(
                DiagnosticDetail("Registrados", registrySnapshot.count.toString()),
                DiagnosticDetail("Instalados", managerState.installedCount.toString()),
                DiagnosticDetail("Activados", managerState.enabledCount.toString()),
                DiagnosticDetail("Con fallos", managerState.failedCount.toString()),
                DiagnosticDetail("Disponibles en catálogo", catalog.size.toString()),
            ),
        )

        val services = buildServices(
            storageReadable = storage.readable,
            managerInitialized = managerState.initialized,
            failedModules = managerState.failedCount,
            connectivity = connectivity,
        )

        val overall = when {
            coreItem.status == DiagnosticStatus.ERROR ||
                storageItem.status == DiagnosticStatus.ERROR -> DiagnosticStatus.ERROR
            coreItem.status == DiagnosticStatus.WARNING ||
                storageItem.status == DiagnosticStatus.WARNING ||
                registryItem.status == DiagnosticStatus.WARNING -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.OK
        }

        return DiagnosticsSnapshot(
            generatedAtEpochMillis = timeProvider.nowEpochMillis(),
            overallStatus = overall,
            core = coreItem,
            storage = storageItem,
            registry = registryItem,
            services = services,
            errors = errors,
            connectivity = connectivity,
            appInfo = appInfo,
            installedModuleCount = managerState.installedCount,
            availableModuleCount = catalog.size,
        )
    }

    private fun buildServices(
        storageReadable: Boolean,
        managerInitialized: Boolean,
        failedModules: Int,
        connectivity: com.nexo.core.contracts.diagnostics.ConnectivityState,
    ): List<ServiceDiagnostic> {
        val services = mutableListOf<ServiceDiagnostic>()

        services += ServiceDiagnostic(
            id = "core",
            name = "Núcleo NEXO",
            state = ServiceState.OPERATIONAL,
            summary = "Versión ${NexoCore.VERSION} en ejecución",
        )
        services += ServiceDiagnostic(
            id = "storage",
            name = "Almacenamiento local",
            state = if (storageReadable) ServiceState.OPERATIONAL else ServiceState.DEGRADED,
            summary = if (storageReadable) "DataStore disponible" else "Lectura de datos con problemas",
        )
        services += ServiceDiagnostic(
            id = "modules",
            name = "Gestor de módulos",
            state = when {
                !managerInitialized -> ServiceState.DEGRADED
                failedModules > 0 -> ServiceState.DEGRADED
                else -> ServiceState.OPERATIONAL
            },
            summary = when {
                !managerInitialized -> "Inicialización pendiente"
                failedModules > 0 -> "$failedModules módulo(s) con fallos aislados"
                else -> "Ciclo de vida y registro operativos"
            },
        )
        services += ServiceDiagnostic(
            id = "connectivity",
            name = "Conectividad",
            state = if (connectivity.isConnected) ServiceState.OPERATIONAL else ServiceState.UNAVAILABLE,
            summary = if (connectivity.isConnected) {
                "Red disponible (${connectivity.transport.name.lowercase()})"
            } else {
                "Sin conexión; NEXO funciona sin conexión"
            },
        )

        // Contratos preparados para fases futuras: no hay implementación en esta entrega.
        services += planned("updates", "Sistema de actualizaciones", "Contrato preparado; descarga y verificación en fase futura")
        services += planned("phone_relay", "Teléfono Android (relevo)", "Contrato preparado; app de teléfono en fase futura")
        services += planned("wear_data_layer", "Wear OS Data Layer", "Contrato preparado; transporte reloj-teléfono en fase futura")
        services += planned("web_desktop", "Aplicación web de escritorio", "Contrato preparado; cliente web en fase futura")
        services += planned("external_services", "Servicios externos", "Contrato preparado; integración en fase futura")
        services += planned("cloud_sync", "Sincronización en la nube", "Contrato preparado; sincronización en fase futura")
        services += planned("module_catalog", "Catálogo de módulos", "Contrato preparado; catálogo firmado en fase futura")
        services += planned("ai_agent", "Agente de IA", "Contrato preparado; agente en fase futura")
        services += planned("private_distribution", "Distribución privada (GitHub)", "Contrato preparado; repositorio privado en fase futura")

        return services
    }

    private fun planned(id: String, name: String, summary: String) = ServiceDiagnostic(
        id = id,
        name = name,
        state = ServiceState.PLANNED,
        summary = summary,
    )
}
