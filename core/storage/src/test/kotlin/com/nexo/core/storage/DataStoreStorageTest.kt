package com.nexo.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.nexo.core.contracts.core.NexoCore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DataStoreStorageTest {

    private val tempDir: File = Files.createTempDirectory("nexo-storage-test").toFile()
    private val dataFile: File = File(tempDir, NexoDataStoreFiles.FILE_NAME)

    private fun CoroutineScope.newDataStore(file: File = dataFile): DataStore<Preferences> =
        NexoDataStoreFactory.create(file, this)

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `preferencias usan valores por defecto cuando no hay datos`() = runTest {
        val repository = DataStoreSettingsRepository(newDataStore())
        assertEquals(com.nexo.core.contracts.settings.NexoSettings(), repository.settings.first())
    }

    @Test
    fun `preferencias persisten cambios y sobreviven a una nueva instancia`() = runTest {
        val firstScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val repository = DataStoreSettingsRepository(firstScope.newDataStore())
        repository.setHapticsEnabled(false)
        repository.setAutoUpdateCheckEnabled(true)
        repository.setDiagnosticsLoggingEnabled(false)

        val stored = repository.settings.first()
        assertFalse(stored.hapticsEnabled)
        assertTrue(stored.autoUpdateCheckEnabled)
        assertFalse(stored.diagnosticsLoggingEnabled)

        // Cerrar la primera instancia (simula el reinicio de la app) y abrir otra sobre el archivo.
        firstScope.coroutineContext[Job]!!.cancelAndJoin()

        val repository2 = DataStoreSettingsRepository(newDataStore())
        assertEquals(stored, repository2.settings.first())
    }

    @Test
    fun `decisiones de modulos se persisten y se leen por separado`() = runTest {
        val store = DataStoreModuleStateStore(newDataStore())
        store.setDecision("nexo.alpha", true)
        store.setDecision("nexo.beta", false)
        store.setDecision("nexo.alpha", false)

        val enablement = store.enablement.first()
        assertFalse("nexo.alpha" in enablement.explicitlyEnabledIds)
        assertTrue("nexo.alpha" in enablement.explicitlyDisabledIds)
        assertTrue("nexo.beta" in enablement.explicitlyDisabledIds)
        assertFalse("nexo.beta" in enablement.explicitlyEnabledIds)
    }

    @Test
    fun `decisiones rechazan identificadores invalidos`() = runTest {
        val store = DataStoreModuleStateStore(newDataStore())
        var threw = false
        try {
            store.setDecision("ID INVALIDO", true)
        } catch (expected: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun `almacenamiento por modulo aisla datos entre modulos`() = runTest {
        val factory = DataStoreModuleScopedStorageFactory(newDataStore())
        val alpha = factory.forModule("nexo.alpha")
        val beta = factory.forModule("nexo.beta")

        alpha.putString("clave", "valor-alpha")
        beta.putString("clave", "valor-beta")

        assertEquals("valor-alpha", alpha.getString("clave"))
        assertEquals("valor-beta", beta.getString("clave"))
        assertEquals(mapOf("clave" to "valor-alpha"), alpha.observe().first())

        alpha.remove("clave")
        assertNull(alpha.getString("clave"))
        assertEquals("valor-beta", beta.getString("clave"))
    }

    @Test
    fun `almacenamiento por modulo rechaza claves y valores invalidos`() = runTest {
        val factory = DataStoreModuleScopedStorageFactory(newDataStore())
        val storage = factory.forModule("nexo.alpha")

        listOf("", "con espacio", "a".repeat(65), "clave/otra").forEach { key ->
            var threw = false
            try {
                storage.putString(key, "v")
            } catch (expected: IllegalArgumentException) {
                threw = true
            }
            assertTrue("clave '$key' debería fallar", threw)
        }

        var valueThrew = false
        try {
            storage.putString("clave", "x".repeat(8_193))
        } catch (expected: IllegalArgumentException) {
            valueThrew = true
        }
        assertTrue(valueThrew)

        var moduleThrew = false
        try {
            factory.forModule("NO VALIDO")
        } catch (expected: IllegalArgumentException) {
            moduleThrew = true
        }
        assertTrue(moduleThrew)
    }

    @Test
    fun `estado de almacenamiento informa archivo, tamano y decisiones`() = runTest {
        val dataStore = newDataStore()
        val provider = DataStoreStorageStatusProvider(dataStore, dataFile)

        val settings = DataStoreSettingsRepository(dataStore)
        val states = DataStoreModuleStateStore(dataStore)
        settings.setHapticsEnabled(false)
        states.setDecision("nexo.alpha", true)
        states.setDecision("nexo.beta", false)
        provider.refresh()

        val status = provider.status.value
        assertTrue(status.readable)
        assertTrue(status.dataFilePresent)
        assertTrue(status.dataFileBytes > 0)
        assertEquals(2, status.persistedDecisionCount)
        assertEquals(NexoCore.STORAGE_SCHEMA_VERSION, status.schemaVersion)
    }

    @Test
    fun `estado de almacenamiento tolera archivo inexistente`() = runTest {
        val missingFile = File(tempDir, "no-existe/nexo.preferences_pb")
        val dataStore = NexoDataStoreFactory.create(missingFile, backgroundScope)
        val provider = DataStoreStorageStatusProvider(dataStore, missingFile)
        provider.refresh()

        // El DataStore crea el archivo al inicializarse; el estado debe ser legible y coherente.
        assertTrue(provider.status.value.readable)
        assertEquals(0, provider.status.value.persistedDecisionCount)
    }
}
