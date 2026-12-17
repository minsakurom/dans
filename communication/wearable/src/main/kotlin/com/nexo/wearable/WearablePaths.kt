package com.nexo.wearable

import com.nexo.core.communication.CommunicationProtocol

/**
 * Mapeo de rutas del contrato NEXO al espacio de rutas de la Data Layer (`/nexo/<ruta>`).
 *
 * El emisor convierte `sync.state` -> `/nexo/sync.state` y el receptor hace el camino inverso.
 * Toda ruta que no sobreviva el mapeo se descarta (flujo entrante) o se rechaza con un motivo
 * explícito (peticiones RPC), de modo que nunca se procesa una ruta malformada.
 */
internal object WearablePaths {

    /** Prefijo único de NEXO en la Data Layer. Coincide con el `pathPrefix` del manifiesto. */
    const val PREFIX: String = "/nexo/"

    /** Réplica del validador de rutas de `com.nexo.core.communication.MessageEnvelope`. */
    private val CONTRACT_PATH = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*$")

    fun isValidContractPath(path: String): Boolean =
        path.isNotEmpty() &&
            path.length <= CommunicationProtocol.MAX_PATH_LENGTH &&
            CONTRACT_PATH.matches(path)

    /** Ruta de Data Layer lista para enviar; `null` si la ruta del contrato no es válida. */
    fun toWireOrNull(path: String): String? =
        if (isValidContractPath(path)) PREFIX + path else null

    /** Ruta del contrato extraída de una ruta entrante; `null` si no es de NEXO o es inválida. */
    fun fromWireOrNull(wirePath: String): String? {
        if (!wirePath.startsWith(PREFIX)) return null
        return wirePath.removePrefix(PREFIX).takeIf { isValidContractPath(it) }
    }
}
