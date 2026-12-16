package com.nexo.core.update

import com.nexo.core.contracts.version.ModuleApiVersion
import com.nexo.core.contracts.version.SemanticVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateContractsTest {

    private fun context(
        phone: Boolean = false,
        direct: Boolean = false,
        adb: Boolean = false,
    ) = UpdateContext(
        currentAppVersion = SemanticVersion(1, 0, 0),
        currentCoreVersion = SemanticVersion(1, 0, 0),
        deviceSdkInt = 36,
        hostModuleApiVersion = ModuleApiVersion.CURRENT,
        phoneRelayAvailable = phone,
        directDownloadAvailable = direct,
        adbDevelopmentMode = adb,
    )

    @Test
    fun `telefono intermediario tiene prioridad sobre descarga directa y adb`() {
        assertEquals(
            UpdateSourceKind.PHONE_RELAY,
            UpdateSourcePolicy.selectSource(context(phone = true, direct = true, adb = true)),
        )
    }

    @Test
    fun `descarga directa se elige si el telefono no esta disponible`() {
        assertEquals(
            UpdateSourceKind.DIRECT_WATCH,
            UpdateSourcePolicy.selectSource(context(phone = false, direct = true, adb = true)),
        )
    }

    @Test
    fun `adb solo se elige en modo desarrollo sin otras fuentes`() {
        assertEquals(
            UpdateSourceKind.ADB_DEVELOPMENT,
            UpdateSourcePolicy.selectSource(context(adb = true)),
        )
    }

    @Test
    fun `sin fuentes disponibles no se selecciona ninguna`() {
        assertNull(UpdateSourcePolicy.selectSource(context()))
    }

    @Test
    fun `checksum sha256 valida longitud y caracteres hexadecimales`() {
        val valid = PackageChecksum(ChecksumAlgorithm.SHA_256, "a".repeat(64))
        assertEquals(64, valid.value.length)

        listOf("", "abc", "z".repeat(64), "a".repeat(63)).forEach { bad ->
            var threw = false
            try {
                PackageChecksum(ChecksumAlgorithm.SHA_256, bad)
            } catch (expected: IllegalArgumentException) {
                threw = true
            }
            assertEquals("checksum '$bad' debería fallar", true, threw)
        }
    }

    @Test
    fun `un candidato puede ser mas nuevo que la version instalada`() {
        val candidate = UpdateCandidate(version = SemanticVersion(1, 1, 0), channel = UpdateChannel.STABLE)
        val current = SemanticVersion(1, 0, 0)
        assertEquals(true, candidate.version.isNewerThan(current))
    }

    @Test
    fun `artefacto de repositorio privado expone version checksum y tamano`() {
        val artifact = RepositoryArtifact(
            id = "app-1.0.1",
            kind = RepositoryArtifactKind.APP_PACKAGE,
            version = SemanticVersion(1, 0, 1),
            downloadUri = "https://example.invalid/nexo/app-1.0.1.apk",
            checksum = PackageChecksum(ChecksumAlgorithm.SHA_256, "b".repeat(64)),
            sizeBytes = 1234L,
        )
        assertEquals(RepositoryArtifactKind.APP_PACKAGE, artifact.kind)
        assertEquals(1234L, artifact.sizeBytes)
        assertEquals(SemanticVersion(1, 0, 1), artifact.version)
    }

    @Test
    fun `artefacto de repositorio rechaza identificador uri y tamano invalidos`() {
        val checksum = PackageChecksum(ChecksumAlgorithm.SHA_256, "c".repeat(64))
        val invalids = listOf(
            { artifact("", "https://example.invalid/a.apk", 1L, checksum) },
            { artifact("app", " ", 1L, checksum) },
            { artifact("app", "https://example.invalid/a.apk", -1L, checksum) },
        )
        invalids.forEach { build ->
            var threw = false
            try {
                build()
            } catch (expected: IllegalArgumentException) {
                threw = true
            }
            assertEquals(true, threw)
        }
    }

    private fun artifact(
        id: String,
        downloadUri: String,
        sizeBytes: Long,
        checksum: PackageChecksum,
    ) = RepositoryArtifact(
        id = id,
        kind = RepositoryArtifactKind.UPDATE_MANIFEST,
        version = SemanticVersion(1, 0, 0),
        downloadUri = downloadUri,
        checksum = checksum,
        sizeBytes = sizeBytes,
    )
}
