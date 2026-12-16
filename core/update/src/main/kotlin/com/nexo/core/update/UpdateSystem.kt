package com.nexo.core.update

import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion

/**
 * CONTRATOS del futuro sistema de actualizaciones de NEXO.
 *
 * En esta fase NO existe implementación: solo se fijan las interfaces y las reglas de selección
 * de fuente. El diseño cubre los requisitos previstos:
 *
 * 1. Consultar si existen versiones nuevas ([UpdateChecker]).
 * 2. Identificar la fuente de descarga disponible ([UpdateSourcePolicy]).
 * 3. Priorizar el teléfono como intermediario ([UpdateSourceKind.PHONE_RELAY]).
 * 4. Permitir descarga directa desde el reloj con Internet ([UpdateSourceKind.DIRECT_WATCH]).
 * 5. Permitir instalación/actualización desde ADB en desarrollo ([UpdateSourceKind.ADB_DEVELOPMENT]).
 * 6. Verificar integridad, firma, compatibilidad y versión ([PackageVerifier]).
 * 7. Evitar instalaciones incompletas (etapa `stage` -> `commit`).
 * 8. Mantener una versión funcional si la actualización falla ([UpdateInstaller.rollback]).
 */
enum class UpdateChannel {
    STABLE,
    BETA,
}

/** Orden de preferencia: teléfono > descarga directa > ADB (solo desarrollo). */
enum class UpdateSourceKind {
    PHONE_RELAY,
    DIRECT_WATCH,
    ADB_DEVELOPMENT,
}

enum class ChecksumAlgorithm {
    SHA_256,
}

data class PackageChecksum(
    val algorithm: ChecksumAlgorithm,
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "El checksum no puede estar vacío" }
        if (algorithm == ChecksumAlgorithm.SHA_256) {
            require(SHA256_HEX.matches(value)) { "El checksum SHA-256 debe tener 64 caracteres hexadecimales" }
        }
    }

    companion object {
        private val SHA256_HEX = Regex("^[a-fA-F0-9]{64}$")
    }
}

/** Datos de una versión publicada que el núcleo puede evaluar antes de descargar nada. */
data class UpdateCandidate(
    val version: SemanticVersion,
    val channel: UpdateChannel,
    val notes: String = "",
    val sizeBytes: Long? = null,
    val expectedSizeBytes: Long? = null,
    val checksum: PackageChecksum? = null,
    val signerCertificateSha256: String? = null,
    val requiredSdkInt: Int? = null,
    val requiredModuleApiVersion: ModuleApiVersion? = null,
) {
    init {
        sizeBytes?.let { require(it >= 0) { "sizeBytes no puede ser negativo" } }
        expectedSizeBytes?.let { require(it >= 0) { "expectedSizeBytes no puede ser negativo" } }
    }
}

/**
 * Contexto de actualización. La disponibilidad de fuentes la determina la capa de comunicación /
 * conectividad; aquí solo se describe para aplicar la política de prioridad.
 */
data class UpdateContext(
    val currentAppVersion: SemanticVersion,
    val currentCoreVersion: SemanticVersion,
    val deviceSdkInt: Int,
    val hostModuleApiVersion: ModuleApiVersion,
    val channel: UpdateChannel = UpdateChannel.STABLE,
    val phoneRelayAvailable: Boolean = false,
    val directDownloadAvailable: Boolean = false,
    val adbDevelopmentMode: Boolean = false,
)

/** Política determinista de selección de fuente. */
object UpdateSourcePolicy {
    fun selectSource(context: UpdateContext): UpdateSourceKind? = when {
        context.phoneRelayAvailable -> UpdateSourceKind.PHONE_RELAY
        context.directDownloadAvailable -> UpdateSourceKind.DIRECT_WATCH
        context.adbDevelopmentMode -> UpdateSourceKind.ADB_DEVELOPMENT
        else -> null
    }
}

data class DownloadedPackage(
    val candidate: UpdateCandidate,
    /** URI local del paquete ya descargado en el almacenamiento privado de la aplicación. */
    val localUri: String,
    val actualSizeBytes: Long,
    val actualChecksum: PackageChecksum,
)

/** Fuente concreta de consulta/descarga: Data Layer del teléfono, red directa o ADB en desarrollo. */
interface UpdateSource {
    val kind: UpdateSourceKind

    suspend fun checkForUpdate(context: UpdateContext): UpdateCandidate?

    suspend fun download(candidate: UpdateCandidate): DownloadedPackage
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val candidate: UpdateCandidate, val source: UpdateSourceKind) : UpdateCheckResult

    data object UpToDate : UpdateCheckResult

    data object NoSourceAvailable : UpdateCheckResult

    data class Failed(val reason: String) : UpdateCheckResult
}

interface UpdateChecker {
    suspend fun checkForUpdate(context: UpdateContext): UpdateCheckResult
}

enum class VerificationFailure {
    INTEGRITY_MISMATCH,
    SIZE_MISMATCH,
    SIGNATURE_MISSING,
    SIGNATURE_MISMATCH,
    INCOMPATIBLE_SDK,
    INCOMPATIBLE_MODULE_API,
    VERSION_NOT_NEWER,
    CHANNEL_MISMATCH,
    MALFORMED_PACKAGE,
}

sealed interface VerificationResult {
    data object Valid : VerificationResult

    data class Invalid(val failures: Set<VerificationFailure>) : VerificationResult {
        init {
            require(failures.isNotEmpty()) { "Invalid requiere al menos un fallo" }
        }
    }

    data class Error(val reason: String) : VerificationResult
}

/**
 * Verifica integridad (checksum y tamaño), firma del paquete, compatibilidad (SDK y API de
 * módulos) y que la versión sea estrictamente más nueva que la instalada.
 */
interface PackageVerifier {
    suspend fun verify(
        packageInfo: DownloadedPackage,
        context: UpdateContext,
        trustedSignerSha256: String,
    ): VerificationResult
}

/** Actualización descargada y verificada, pendiente de confirmación atómica. */
data class StagedUpdate(
    val stagingId: String,
    val candidate: UpdateCandidate,
    val verifiedPackageUri: String,
)

sealed interface InstallCommitResult {
    data class Installed(val version: SemanticVersion) : InstallCommitResult

    /**
     * La instalación no se completó. [activeVersionPreserved] debe ser `true` cuando el sistema
     * mantiene operativa la versión anterior (requisito de rollback).
     */
    data class Failed(
        val reason: String,
        val rollbackPerformed: Boolean,
        val activeVersionPreserved: Boolean,
    ) : InstallCommitResult
}

/**
 * Instalador transaccional:
 * - [stage] copia y valida el paquete en un área temporal (nunca deja una instalación a medias).
 * - [commit] aplica la actualización y, si falla, conserva la versión activa anterior.
 * - [rollback] revierte una etapa fallida.
 */
interface UpdateInstaller {
    suspend fun stage(packageInfo: DownloadedPackage): StagedUpdate

    suspend fun commit(staged: StagedUpdate): InstallCommitResult

    suspend fun rollback(staged: StagedUpdate): Boolean
}

enum class UpdateStage {
    CHECK,
    DOWNLOAD,
    VERIFY,
    STAGE,
    COMMIT,
    ROLLBACK,
}

sealed interface UpdateOutcome {
    data object UpToDate : UpdateOutcome

    data object NoSourceAvailable : UpdateOutcome

    data class ReadyToInstall(val packageInfo: DownloadedPackage, val source: UpdateSourceKind) : UpdateOutcome

    data class Installed(val version: SemanticVersion) : UpdateOutcome

    data class Rejected(val verification: VerificationResult) : UpdateOutcome

    data class Failed(
        val stage: UpdateStage,
        val reason: String,
        val activeVersionPreserved: Boolean,
    ) : UpdateOutcome
}

/** Orquestador de alto nivel que combina consulta, descarga, verificación, etapa y confirmación. */
interface UpdateOrchestrator {
    suspend fun checkAndPrepare(context: UpdateContext): UpdateOutcome

    suspend fun installPrepared(context: UpdateContext, packageInfo: DownloadedPackage): UpdateOutcome
}

enum class RepositoryArtifactKind {
    UPDATE_MANIFEST,
    APP_PACKAGE,
    MODULE_PACKAGE,
}

/** Artefacto publicado en un repositorio privado de distribución. */
data class RepositoryArtifact(
    val id: String,
    val kind: RepositoryArtifactKind,
    val version: SemanticVersion,
    /** URI de descarga ya resuelta por la implementación (nunca incluye credenciales). */
    val downloadUri: String,
    val checksum: PackageChecksum,
    val sizeBytes: Long,
) {
    init {
        require(id.isNotBlank()) { "El identificador del artefacto no puede estar vacío" }
        require(downloadUri.isNotBlank()) { "La URI de descarga no puede estar vacía" }
        require(sizeBytes >= 0) { "El tamaño del artefacto no puede ser negativo" }
    }
}

/**
 * CONTRATO del repositorio privado de distribución (por ejemplo, GitHub Releases privado).
 *
 * El repositorio solo publica manifiestos y paquetes firmados; la verificación real la realiza
 * [PackageVerifier] antes de instalar. Las credenciales de acceso se inyectan en la implementación
 * concreta y **nunca** forman parte de este contrato, del código ni del APK.
 */
interface PrivateDistributionRepository {
    suspend fun listArtifacts(channel: UpdateChannel): List<RepositoryArtifact>

    suspend fun findArtifact(artifactId: String): RepositoryArtifact?
}
