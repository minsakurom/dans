package com.nexo.core.contracts.diagnostics

import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import kotlinx.coroutines.flow.StateFlow

enum class DiagnosticStatus {
    OK,
    WARNING,
    ERROR,
}

data class DiagnosticDetail(
    val label: String,
    val value: String,
)

data class DiagnosticItem(
    val id: String,
    val title: String,
    val status: DiagnosticStatus,
    val summary: String,
    val details: List<DiagnosticDetail> = emptyList(),
)

enum class ServiceState {
    /** Servicio en funcionamiento. */
    OPERATIONAL,

    /** Servicio disponible con avisos o funcionamiento parcial. */
    DEGRADED,

    /** Servicio no disponible en este momento (por ejemplo, sin conexión). */
    UNAVAILABLE,

    /** Contrato preparado; implementación prevista para una fase futura. */
    PLANNED,
}

data class ServiceDiagnostic(
    val id: String,
    val name: String,
    val state: ServiceState,
    val summary: String,
)

/** Error registrado por el núcleo, ya saneado: nunca contiene trazas ni datos sensibles. */
data class ErrorRecord(
    val timestampEpochMillis: Long,
    val source: String,
    val code: String,
    val message: String,
)

/**
 * Punto de entrada para que cualquier componente informe de un error controlado.
 * El mensaje debe describir el fallo sin incluir datos sensibles ni trazas completas.
 */
fun interface ErrorReporter {
    fun report(source: String, code: String, message: String)
}

interface ErrorLogReader {
    val errors: StateFlow<List<ErrorRecord>>
}

data class StorageStatus(
    val readable: Boolean = true,
    val dataFilePresent: Boolean = false,
    val dataFileBytes: Long = 0L,
    val persistedDecisionCount: Int = 0,
    val schemaVersion: Int = 1,
)

/** Estado del almacenamiento local, calculado bajo demanda. */
interface StorageStatusProvider {
    val status: StateFlow<StorageStatus>

    suspend fun refresh()
}

data class AppInfo(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val debuggable: Boolean,
    val coreVersion: SemanticVersion,
    val moduleApiVersion: ModuleApiVersion,
)

interface AppInfoProvider {
    val appInfo: AppInfo
}

/** Fotografía completa del estado de NEXO para la pantalla de diagnóstico. */
data class DiagnosticsSnapshot(
    val generatedAtEpochMillis: Long,
    val overallStatus: DiagnosticStatus,
    val core: DiagnosticItem,
    val storage: DiagnosticItem,
    val registry: DiagnosticItem,
    val services: List<ServiceDiagnostic>,
    val errors: List<ErrorRecord>,
    val connectivity: ConnectivityState,
    val appInfo: AppInfo,
    val installedModuleCount: Int,
    val availableModuleCount: Int,
)

interface DiagnosticsService {
    val snapshot: StateFlow<DiagnosticsSnapshot>

    /** Fuerza la relectura de fuentes bajo demanda (almacenamiento y conectividad). */
    suspend fun refresh()
}
