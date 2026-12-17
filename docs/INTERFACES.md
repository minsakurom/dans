# Contratos e interfaces de NEXO

Todos los contratos públicos viven en `:core:contracts` (Kotlin/JVM, sin Android), excepto los de
actualizaciones (`:core:update`) y comunicación (`:core:communication`). Las implementaciones
Android están en `:core:kernel`, `:core:storage` y `:core:diagnostics`.

## 1. Versiones

### `SemanticVersion`

`MAYOR.MENOR.PARCHE`, comparable, con `parse`, `parseOrNull` e `isNewerThan`.

### `ModuleApiVersion`

`MAYOR.MENOR` del contrato de módulos. Reglas:

- Un módulo declara la versión **mínima** que necesita.
- El núcleo acepta el módulo si `major` coincide y `minor` del host es mayor o igual.
- Un cambio incompatible incrementa `MAYOR`; añadir algo compatible incrementa `MENOR`.

`NexoCore` publica:

```kotlin
object NexoCore {
    const val NAME = "NEXO"
    val VERSION = SemanticVersion(1, 0, 0)
    val MODULE_API_VERSION = ModuleApiVersion(1, 0)
    const val STORAGE_SCHEMA_VERSION = 1
}
```

## 2. Descriptor de módulo

```kotlin
data class ModuleDescriptor(
    val id: String,
    val name: String,
    val version: SemanticVersion,
    val description: String,
    val author: String,
    val apiVersion: ModuleApiVersion = ModuleApiVersion.CURRENT,
    val capabilities: Set<ModuleCapability> = emptySet(),
    val enabledByDefault: Boolean = false,
    val minCoreVersion: SemanticVersion? = null,
)

enum class ModuleOrigin { BUILT_IN, BUNDLED, CATALOG }
```

Validación (`ModuleDescriptorValidator`) antes de registrar:

| Regla | Límite |
| --- | --- |
| `id` | 3–64 caracteres, `^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)*$` |
| `name` | no vacío, ≤ 60 caracteres |
| `description` | no vacía, ≤ 400 caracteres |
| `author` | no vacío, ≤ 60 caracteres |
| capacidades | ≤ 16; id `^[a-z][a-z0-9_]*$`; descripción no vacía |
| API | mismo `major`; `minor` ≤ host |
| `minCoreVersion` | ≤ versión del núcleo |

Resultado: `ModuleValidationResult.Valid` o `Invalid(List<ModuleValidationError>)`.

## 3. Ciclo de vida de un módulo

```kotlin
interface NexoModule {
    suspend fun onCreate(context: ModuleContext) {}
    suspend fun onEnable(context: ModuleContext) {}
    suspend fun onDisable(context: ModuleContext) {}
    suspend fun onDestroy() {}
}

fun interface ModuleFactory {
    fun create(): NexoModule
}
```

Secuencia garantizada por el gestor:

- Activar: `create()` → `onCreate()` → `onEnable()`.
- Desactivar: `onDisable()` → `onDestroy()`; la instancia se descarta.
- Un módulo fallido o deshabilitado nunca conserva instancia viva.
- Cualquier excepción (excepto `CancellationException`) se aísla, se registra y deja el módulo en
  `FAILED` con un `lastError` saneado.

### Contexto

```kotlin
interface ModuleContext {
    val moduleId: String
    val hostVersion: SemanticVersion
    val moduleApiVersion: ModuleApiVersion
    val storage: ModuleScopedStorage
    val logger: ModuleLogger
}

interface ModuleScopedStorage {
    suspend fun getString(key: String): String?
    suspend fun putString(key: String, value: String)
    suspend fun remove(key: String)
    fun observe(): Flow<Map<String, String>>
}

interface ModuleLogger {
    fun info(message: String)
    fun warn(message: String)
    fun error(message: String)
}
```

- No se entrega `Context` de Android ni acceso al contenedor.
- Las claves son locales al módulo; el núcleo las prefija con `module_data_<id>.`.
- Claves válidas: 1–64 caracteres sin espacios ni `/`; valor máximo 8192 caracteres.
- `info` no se almacena en esta fase; `warn`/`error` van al registro de diagnóstico.

## 4. Registro

```kotlin
data class ModuleEntry(
    val descriptor: ModuleDescriptor,
    val factory: ModuleFactory,
    val origin: ModuleOrigin = ModuleOrigin.BUILT_IN,
)

interface ModuleRegistry {
    val snapshot: StateFlow<ModuleRegistrySnapshot>
    fun register(entry: ModuleEntry): ModuleRegistrationResult
    fun unregister(moduleId: String): Boolean
    fun entry(moduleId: String): ModuleEntry?
}

sealed interface ModuleRegistrationResult {
    data object Registered
    data object DuplicateId
    data class Rejected(val errors: List<ModuleValidationError>)
}
```

`entry()` es de uso interno del núcleo (expone la fábrica). La UI solo ve `RegisteredModule`
(descriptor + origen) mediante `snapshot`.

### Catálogo

```kotlin
data class AvailableModule(
    val id: String,
    val name: String,
    val description: String,
    val latestVersion: SemanticVersion,
    val origin: ModuleOrigin = ModuleOrigin.CATALOG,
)

interface ModuleCatalog {
    val modules: StateFlow<List<AvailableModule>>
}
```

En esta fase la implementación es `EmptyModuleCatalog`.

## 5. Gestor de módulos

```kotlin
enum class ModuleRuntimeState { DISABLED, ENABLED, FAILED }

data class ModuleInfo(
    val descriptor: ModuleDescriptor,
    val origin: ModuleOrigin,
    val state: ModuleRuntimeState,
    val lastError: String? = null,
)

data class ModuleManagerState(
    val initialized: Boolean = false,
    val modules: List<ModuleInfo> = emptyList(),
    val busyModuleIds: Set<String> = emptySet(),
)

sealed interface ModuleOperationResult {
    data object Success
    data object ModuleNotFound
    data object NoChange
    data class Failure(val message: String)
}

interface ModuleManager {
    val state: StateFlow<ModuleManagerState>
    suspend fun initialize()
    suspend fun refresh()
    suspend fun setEnabled(moduleId: String, enabled: Boolean): ModuleOperationResult
}
```

`ModuleEnablement` guarda las decisiones explícitas (`explicitlyEnabledIds`,
`explicitlyDisabledIds`); si no hay decisión, se usa `enabledByDefault`.

## 6. Ajustes

```kotlin
data class NexoSettings(
    val hapticsEnabled: Boolean = true,
    val autoUpdateCheckEnabled: Boolean = false,
    val diagnosticsLoggingEnabled: Boolean = true,
)

interface SettingsRepository {
    val settings: Flow<NexoSettings>
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setAutoUpdateCheckEnabled(enabled: Boolean)
    suspend fun setDiagnosticsLoggingEnabled(enabled: Boolean)
}
```

`autoUpdateCheckEnabled` está preparada para el futuro sistema de actualizaciones; en esta fase no
dispara ninguna comprobación.

## 7. Conectividad

```kotlin
enum class NetworkTransport { NONE, WIFI, CELLULAR, ETHERNET, BLUETOOTH, OTHER }

data class ConnectivityState(
    val isConnected: Boolean = false,
    val isInternetValidated: Boolean = false,
    val transport: NetworkTransport = NetworkTransport.NONE,
    val isMetered: Boolean = false,
)

interface ConnectivityMonitor {
    val state: StateFlow<ConnectivityState>
    fun refresh()
}
```

Es opcional: si falta el permiso o el servicio, informa "sin conexión" y NEXO sigue funcionando.

## 8. Diagnóstico

```kotlin
enum class DiagnosticStatus { OK, WARNING, ERROR }
enum class ServiceState { OPERATIONAL, DEGRADED, UNAVAILABLE, PLANNED }

data class DiagnosticItem(
    val id: String, val title: String, val status: DiagnosticStatus,
    val summary: String, val details: List<DiagnosticDetail> = emptyList(),
)

data class ServiceDiagnostic(
    val id: String, val name: String, val state: ServiceState, val summary: String,
)

data class ErrorRecord(
    val timestampEpochMillis: Long, val source: String,
    val code: String, val message: String,
)

interface DiagnosticsService {
    val snapshot: StateFlow<DiagnosticsSnapshot>
    suspend fun refresh()
}
```

`DiagnosticsSnapshot` incluye estado general, núcleo, almacenamiento, registro de módulos,
servicios, errores, conectividad, información de app y contadores de módulos.

```kotlin
fun interface ErrorReporter {
    fun report(source: String, code: String, message: String)
}

interface ErrorLogReader {
    val errors: StateFlow<List<ErrorRecord>>
}
```

Los mensajes deben describir el fallo sin datos sensibles ni trazas completas.

## 9. Sistema de actualizaciones (solo contratos)

```kotlin
enum class UpdateSourceKind { PHONE_RELAY, DIRECT_WATCH, ADB_DEVELOPMENT }
enum class UpdateChannel { STABLE, BETA }
enum class ChecksumAlgorithm { SHA_256 }

object UpdateSourcePolicy {
    fun selectSource(context: UpdateContext): UpdateSourceKind?
    // prioridad: teléfono > descarga directa > ADB
}

interface UpdateSource {
    val kind: UpdateSourceKind
    suspend fun checkForUpdate(context: UpdateContext): UpdateCandidate?
    suspend fun download(candidate: UpdateCandidate): DownloadedPackage
}

interface PackageVerifier {
    suspend fun verify(
        packageInfo: DownloadedPackage,
        context: UpdateContext,
        trustedSignerSha256: String,
    ): VerificationResult
}

interface UpdateInstaller {
    suspend fun stage(packageInfo: DownloadedPackage): StagedUpdate
    suspend fun commit(staged: StagedUpdate): InstallCommitResult
    suspend fun rollback(staged: StagedUpdate): Boolean
}

interface UpdateOrchestrator {
    suspend fun checkAndPrepare(context: UpdateContext): UpdateOutcome
    suspend fun installPrepared(context: UpdateContext, packageInfo: DownloadedPackage): UpdateOutcome
}
```

`VerificationFailure` cubre integridad, tamaño, firma ausente/incorrecta, SDK, API de módulos,
versión no más nueva, canal y paquete malformado. `InstallCommitResult.Failed` exige
`activeVersionPreserved` para garantizar que un fallo no deja el reloj sin versión funcional.

### Repositorio privado de distribución

```kotlin
enum class RepositoryArtifactKind { UPDATE_MANIFEST, APP_PACKAGE, MODULE_PACKAGE }

data class RepositoryArtifact(
    val id: String,
    val kind: RepositoryArtifactKind,
    val version: SemanticVersion,
    val downloadUri: String,
    val checksum: PackageChecksum,
    val sizeBytes: Long,
)

interface PrivateDistributionRepository {
    suspend fun listArtifacts(channel: UpdateChannel): List<RepositoryArtifact>
    suspend fun findArtifact(artifactId: String): RepositoryArtifact?
}
```

Pensado para un repositorio privado tipo GitHub Releases. Solo publica manifiestos y paquetes
firmados; las credenciales se inyectan en la implementación y nunca forman parte del contrato, del
código ni del APK.

## 10. Comunicación (solo contratos)

```kotlin
object CommunicationProtocol {
    const val VERSION = 1
    const val MAX_PAYLOAD_BYTES = 256 * 1024
    const val MAX_PATH_LENGTH = 128
    const val MAX_PEER_ID_LENGTH = 64
}

enum class PeerKind { PHONE, WATCH, WEB_DESKTOP, EXTERNAL_SERVICE, CLOUD }
enum class TransportKind { WEAR_DATA_LAYER, DIRECT_NETWORK, CLOUD }

interface Transport {
    val kind: TransportKind
    val capabilities: TransportCapabilities
    suspend fun discoverPeers(): List<PeerDescriptor>
    suspend fun send(envelope: MessageEnvelope): TransportSendResult
    fun incoming(): Flow<MessageEnvelope>
}

interface WearDataLayerPort : Transport {
    suspend fun isPhoneReachable(): Boolean
}

interface CloudSyncPort {
    suspend fun push(documentId: String, payload: MessagePayload): TransportSendResult
    suspend fun pull(documentId: String, sinceEpochMillis: Long? = null): MessagePayload?
}

interface ExternalServicePort {
    suspend fun request(endpointId: String, payload: MessagePayload): MessagePayload
}

interface CommunicationHub {
    val transports: Flow<List<TransportKind>>
    suspend fun send(envelope: MessageEnvelope, preferred: TransportKind? = null): TransportSendResult
    fun incoming(): Flow<MessageEnvelope>
}
```

`MessageEnvelope` valida id, ruta (`sync.state`, `modules.catalog`, …), versión de protocolo y
tamaño de carga. `MessagePayload` valida `contentType` y el máximo de bytes.

### Agente de IA

```kotlin
data class AiAgentRequest(
    val conversationId: String,
    val prompt: MessagePayload,
)

interface AiAgentPort {
    suspend fun send(request: AiAgentRequest): MessagePayload
}
```

El núcleo solo conoce este puerto. La implementación decide el servicio y la autenticación; las
credenciales no están en el contrato ni en el APK y las acciones sensibles deben confirmarse en la
UI.

## 11. Navegación y diseño

```kotlin
enum class NexoDestination(val route: String) {
    MODULES("modules"),       // inicio
    OPTIONS("options"),
    SETTINGS("settings"),
    DIAGNOSTICS("diagnostics"),
    UPDATES("updates"),
    ABOUT("about");

    companion object {
        val START = MODULES
        fun fromRoute(route: String?): NexoDestination?
    }
}

interface NexoNavigator {
    fun navigateTo(destination: NexoDestination)
    fun navigateBack(): Boolean
}
```

El rediseño 1.1.0 cambia el inicio a `modules` y añade `options`, `updates` y `about`; las rutas
`modules`, `settings` y `diagnostics` se conservan. El splash vive en `:app` antes del `NavHost`.

Componentes de `:core:designsystem`: `NexoScreen` (título fijo, insets de barra de estado y pie
opcional), `NexoSectionLabel`, `NexoStatusBadge`, `NexoStatusTone`, `NexoCard`, `NexoDetailRow`,
`NexoSwitchRow`, `NexoNavRow`, `NexoFooterLink`, `NexoEmptyState` y `NexoMonogram`; tema morado
oscuro en `NexoTheme` / `NexoPalette` / `NexoDarkColorScheme`.

### Interfaces del módulo Nexo Health (`modules/health`)

```kotlin
interface HealthSensorGateway {
    val capabilities: StateFlow<HealthCapabilities>
    val liveHeartRate: StateFlow<HeartRateSnapshot>
    val dailyActivity: StateFlow<ActivitySnapshot>
    val serviceStatus: StateFlow<HealthServicesStatus>
    suspend fun refreshCapabilities()
    suspend fun startHeartRateMeasure()
    suspend fun stopHeartRateMeasure()
    suspend fun startPassiveUpdates()
    suspend fun stopAll()
}

interface HealthHistoryRepository {
    val history: StateFlow<List<DailyHealthSummary>>
    val heartRateHistory: StateFlow<List<HeartRateSample>>
    val preferences: StateFlow<HealthModulePreferences>
    suspend fun bindStorage(storage: ModuleScopedStorage)
    suspend fun clearAllData()
}
```

`NexoHealthModule` se registra mediante `NexoModule` con descriptor `nexo.health` versión `1.0.0`.
`HealthSensorGateway` desacopla Health Services del dominio y permite pruebas con sustitutos; el
repositorio persiste en el almacenamiento aislado que entrega el núcleo. Los datos llevan estado de
actualidad y origen (`SENSOR`, `ESTIMATED` o `UNAVAILABLE`) para que la UI no confunda estimaciones
con mediciones. La implementación Android usa `BODY_SENSORS` y `ACTIVITY_RECOGNITION`.

## 12. Compatibilidad y evolución

- Los contratos de `core:contracts` son la superficie pública. Cambiar una firma existente es un
  cambio incompatible: incrementar `MODULE_API_VERSION.major`.
- Añadir métodos con implementación por defecto o nuevos tipos es compatible: incrementar
  `minor`.
- Los módulos declaran `apiVersion` y `minCoreVersion`; el registro los rechaza antes de ejecutar
  código si no son compatibles.
- Las rutas de navegación y las claves de DataStore son estables; cambiarlas requiere migración y
  aumento de `STORAGE_SCHEMA_VERSION`.
- Los contratos de actualización y comunicación están aislados en sus propios módulos para poder
  implementarlos sin tocar el núcleo.

## 13. Contrato compartido con NEXO PHONE

`core:sync` define `WatchSnapshot`, `RemoteModuleSummary`, `RemoteServiceSummary`, `WatchCommand`, `WatchResponse` y `SyncCodec`. El snapshot contiene versiones del reloj y metadatos mínimos del registro; nunca incluye `ModuleInfo.lastError`, almacenamiento aislado ni muestras de salud.

`WatchCommand("snapshot")` solicita estado actual. `WatchCommand("set_module_enabled", moduleId, enabled)` solo se acepta en una solicitud directa en vivo; la app no encola comandos desconectados. Las respuestas tienen un código de resultado acotado. Las rutas públicas del adaptador Wearable usan el prefijo `/nexo/` y limitan las cargas al máximo del transporte. El `applicationId` y la firma de ambos APK deben coincidir para que Wear OS Data Layer los empareje.
