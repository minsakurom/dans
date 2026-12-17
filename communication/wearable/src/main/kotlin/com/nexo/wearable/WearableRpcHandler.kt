package com.nexo.wearable

/**
 * Manejador de peticiones RPC recibidas a través de la Data Layer de Wear OS.
 *
 * La `Application` del proceso debe implementar esta interfaz para que
 * [NexoWearableListenerService] pueda responder a las peticiones enviadas con
 * `WearableDataLayerTransport.send()` o `WearableDataLayerTransport.request()`.
 *
 * - [path] es la ruta del contrato NEXO, ya sin el prefijo de transporte (`sync.state`, no
 *   `/nexo/sync.state`).
 * - [payload] es la carga binaria tal y como la envió el emisor (máximo 100 KiB).
 * - Devolver `null` indica que la petición no tiene respuesta: el emisor recibe un fallo
 *   explícito, nunca una entrega falsa.
 * - Las excepciones también se propagan al emisor como fallo.
 *
 * Las respuestas viajan en vivo por `MessageClient.sendRequest`; este módulo no implementa
 * cola duradera offline y no exporta datos de salud.
 */
interface WearableRpcHandler {
    suspend fun handle(path: String, payload: ByteArray): ByteArray?
}
