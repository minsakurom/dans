package com.nexo.core.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Sanitized cross-device state. Never include module storage or health measurements here. */
@Serializable
data class WatchSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA,
    val capturedAtEpochMillis: Long,
    val appVersion: String,
    val coreVersion: String,
    val moduleApiVersion: String,
    val modules: List<RemoteModuleSummary>,
    val services: List<RemoteServiceSummary> = emptyList(),
) {
    init {
        require(schemaVersion == CURRENT_SCHEMA)
        require(capturedAtEpochMillis > 0)
        require(appVersion.length <= 64 && coreVersion.length <= 64 && moduleApiVersion.length <= 16)
        require(modules.size <= 128 && services.size <= 64)
    }

    companion object { const val CURRENT_SCHEMA = 1 }
}

@Serializable
data class RemoteModuleSummary(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val origin: String = "BUILT_IN",
    val capabilities: List<String> = emptyList(),
    val enabled: Boolean,
    val compatible: Boolean,
    val status: String,
) {
    init {
        require(id.isNotBlank() && id.length <= 128)
        require(name.isNotBlank() && name.length <= 128)
        require(version.length <= 64 && status.length <= 48 && description.length <= 300)
        require(origin in setOf("BUILT_IN", "BUNDLED", "CATALOG"))
        require(capabilities.size <= 32 && capabilities.all { it.isNotBlank() && it.length <= 64 })
    }
}

@Serializable
data class RemoteServiceSummary(val id: String, val state: String) {
    init { require(id.length <= 64 && state.length <= 48) }
}

@Serializable
data class WatchCommand(val action: String, val moduleId: String? = null, val enabled: Boolean? = null) {
    init {
        require(action in setOf("snapshot", "set_module_enabled"))
        require((action == "set_module_enabled") == (moduleId != null && enabled != null))
        require(moduleId == null || (moduleId.isNotBlank() && moduleId.length <= 128))
    }
}

@Serializable
data class WatchResponse(val snapshot: WatchSnapshot? = null, val accepted: Boolean = true, val message: String? = null) {
    init { require(message == null || (message.length <= 48 && message.matches(Regex("^[A-Z0-9_]+$")))) }
}

object SyncCodec {
    private val json = Json { ignoreUnknownKeys = false; explicitNulls = false }
    fun encodeSnapshot(snapshot: WatchSnapshot): ByteArray = json.encodeToString(WatchSnapshot.serializer(), snapshot).encodeToByteArray()
    fun decodeSnapshot(bytes: ByteArray): WatchSnapshot = json.decodeFromString(WatchSnapshot.serializer(), bytes.decodeToString())
    fun encodeCommand(command: WatchCommand): ByteArray = json.encodeToString(WatchCommand.serializer(), command).encodeToByteArray()
    fun decodeCommand(bytes: ByteArray): WatchCommand = json.decodeFromString(WatchCommand.serializer(), bytes.decodeToString())
    fun encodeResponse(response: WatchResponse): ByteArray = json.encodeToString(WatchResponse.serializer(), response).encodeToByteArray()
    fun decodeResponse(bytes: ByteArray): WatchResponse = json.decodeFromString(WatchResponse.serializer(), bytes.decodeToString())
}
