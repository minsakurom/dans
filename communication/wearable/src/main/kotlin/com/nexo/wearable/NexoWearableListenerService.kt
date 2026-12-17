package com.nexo.wearable

import android.app.Application
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Despachador de peticiones RPC de la Data Layer hacia la `Application` del proceso.
 *
 * Solo recibe peticiones bajo `/nexo/` (el filtro `REQUEST_RECEIVED` vive en el manifiesto de
 * este módulo). Cada petición se responde exactamente una vez:
 *
 * - [WearableRpcHandler.handle] devuelve bytes -> respuesta exitosa.
 * - devuelve `null` o lanza -> fallo honesto para el emisor (nunca una entrega falsa).
 * - ruta inválida o `Application` sin [WearableRpcHandler] -> fallo honesto para el emisor.
 *
 * El despacho corre en un alcance supervisado de IO; [onDestroy] completa las peticiones
 * pendientes con fallo antes de cancelarlo, para que el emisor nunca se quede colgado.
 * No hay cola duradera: si el proceso muere antes de responder, el emisor recibe el fallo
 * que produzca Google Play Services.
 */
class NexoWearableListenerService : WearableListenerService() {

    /** Alcance supervisado en IO: aísla fallos y cancelaciones de cada manejador. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Peticiones en vuelo; se completan (éxito o fallo) exactamente una vez. */
    private val pending = ConcurrentHashMap.newKeySet<TaskCompletionSource<ByteArray>>()

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray> {
        val source = TaskCompletionSource<ByteArray>()

        val contractPath = WearablePaths.fromWireOrNull(path)
        if (contractPath == null) {
            source.trySetException(WearableRpcException("ruta no válida para NEXO: '$path'"))
            return source.task
        }

        WearablePayloads.rejectionReason(request)?.let { reason ->
            source.trySetException(WearableRpcException(reason))
            return source.task
        }

        val handler = rpcHandler()
        if (handler == null) {
            source.trySetException(
                WearableRpcException("la Application no implementa WearableRpcHandler"),
            )
            return source.task
        }

        pending.add(source)
        scope.launch {
            try {
                when (val response = handler.handle(contractPath, request)) {
                    null -> source.trySetException(
                        WearableRpcException("el manejador no produjo respuesta para '$contractPath'"),
                    )
                    else -> {
                        val rejection = WearablePayloads.rejectionReason(response)
                        if (rejection != null) {
                            source.trySetException(WearableRpcException("respuesta inválida: $rejection"))
                        } else {
                            source.trySetResult(response)
                        }
                    }
                }
            } catch (e: CancellationException) {
                source.trySetException(WearableRpcException("el servicio se detuvo antes de responder"))
                throw e
            } catch (e: Exception) {
                source.trySetException(e)
            } finally {
                pending.remove(source)
            }
        }
        return source.task
    }

    override fun onDestroy() {
        // Completar con fallo antes de cancelar: el emisor nunca debe esperar para siempre.
        pending.forEach { source ->
            source.trySetException(WearableRpcException("el servicio fue destruido antes de responder"))
        }
        pending.clear()
        scope.cancel()
        super.onDestroy()
    }

    private fun rpcHandler(): WearableRpcHandler? = application as? WearableRpcHandler
}
