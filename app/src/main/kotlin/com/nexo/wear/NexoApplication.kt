package com.nexo.wear

import android.app.Application
import com.nexo.core.sync.SyncCodec
import com.nexo.core.sync.WatchCommand
import com.nexo.core.sync.WatchResponse
import com.nexo.wearable.WearableRpcHandler

/**
 * Punto de entrada de NEXO.
 *
 * Crea el contenedor de dependencias manual (sin frameworks de inyección) y arranca el núcleo en
 * segundo plano. Ninguna inicialización bloquea el hilo principal.
 */
class NexoApplication : Application(), WearableRpcHandler {

    lateinit var container: NexoContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = NexoContainer(this).also { it.start() }
    }

    override suspend fun handle(path: String, payload: ByteArray): ByteArray? {
        if (path != "sync.request") return null
        val command = SyncCodec.decodeCommand(payload)
        val response = when (command.action) {
            "snapshot" -> {
                val snapshot = container.createWatchSnapshot()
                    ?: return SyncCodec.encodeResponse(WatchResponse(accepted = false, message = "CORE_INITIALIZING"))
                WatchResponse(snapshot = snapshot)
            }
            "set_module_enabled" -> {
                val moduleId = requireNotNull(command.moduleId)
                val enabled = requireNotNull(command.enabled)
                val changed = container.setWatchModuleEnabled(moduleId, enabled)
                WatchResponse(
                    snapshot = if (changed) container.createWatchSnapshot() else null,
                    accepted = changed,
                    message = if (changed) null else "MODULE_ACTION_FAILED",
                )
            }
            else -> WatchResponse(accepted = false, message = "UNSUPPORTED_ACTION")
        }
        return SyncCodec.encodeResponse(response)
    }
}
