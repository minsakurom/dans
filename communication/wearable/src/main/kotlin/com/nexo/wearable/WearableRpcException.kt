package com.nexo.wearable

/**
 * Fallo honesto de una petición RPC sobre la Data Layer: ruta inválida, sin manejador
 * [WearableRpcHandler], Google Play Services no disponible, destino desconectado o respuesta
 * ausente. El emisor siempre recibe este motivo en lugar de una entrega falsa.
 */
class WearableRpcException(val reason: String) : IllegalStateException(reason)
