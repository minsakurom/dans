package com.nexo.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SyncCodecTest {
    @Test fun commandRoundTrips() {
        val command = WatchCommand("set_module_enabled", "nexo.health", true)
        assertEquals(command, SyncCodec.decodeCommand(SyncCodec.encodeCommand(command)))
    }

    @Test fun invalidActionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { WatchCommand("execute_code") }
    }

    @Test fun moduleCommandRequiresModuleId() {
        assertThrows(IllegalArgumentException::class.java) { WatchCommand("set_module_enabled", "nexo.health") }
    }

    @Test fun snapshotRoundTripsOnlySanitizedRemoteSummary() {
        val snapshot = WatchSnapshot(
            capturedAtEpochMillis = 1_800_000_000_000,
            appVersion = "1.1.0",
            coreVersion = "1.0.0",
            moduleApiVersion = "1.0",
            modules = listOf(
                RemoteModuleSummary(
                    id = "nexo.health",
                    name = "Nexo Health",
                    version = "1.0.0",
                    enabled = true,
                    compatible = true,
                    status = "enabled",
                ),
            ),
        )
        assertEquals(snapshot, SyncCodec.decodeSnapshot(SyncCodec.encodeSnapshot(snapshot)))
    }

    @Test fun schemaVersionMustBeSupported() {
        assertThrows(IllegalArgumentException::class.java) {
            WatchSnapshot(schemaVersion = 99, capturedAtEpochMillis = 1, appVersion = "1", coreVersion = "1", moduleApiVersion = "1.0", modules = emptyList())
        }
    }
}
