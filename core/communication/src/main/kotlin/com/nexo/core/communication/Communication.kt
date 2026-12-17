package com.nexo.core.communication

import kotlinx.coroutines.flow.Flow

/**
 * CONTRATOS de la futura capa de comunicación de NEXO.
 *
 * En esta fase NO existe implementación. Los contratos preparan la incorporación de:
 * - Teléfono Android (Wear OS Data Layer).
 * - Aplicación web de escritorio.
 * - Servicios externos.
 * - Sincronización en la nube.
 *
 * Toda comunicación entre dispositivos usa mensajes versionados ([MessageEnvelope.protocolVersion])
 * con un tamaño máximo de carga útil, de modo que el núcleo pueda rechazar mensajes malformados.
 */
object CommunicationProtocol {
    const val VERSION: Int = 1
    const val MAX_PAYLOAD_BYTES: Int = 256 * 1024
    const val MAX_PATH_LENGTH: Int = 128
    const val MAX_PEER_ID_LENGTH: Int = 64
}

enum class PeerKind {
    PHONE,
    WATCH,
    WEB_DESKTOP,
    EXTERNAL_SERVICE,
    CLOUD,
}

enum class TransportKind {
    WEAR_DATA_LAYER,
    DIRECT_NETWORK,
    CLOUD,
}

data class PeerDescriptor(
    val id: String,
    val kind: PeerKind,
    val displayName: String,
    val protocolVersion: Int = CommunicationProtocol.VERSION,
) {
    init {
        require(id.isNotBlank() && id.length <= CommunicationProtocol.MAX_PEER_ID_LENGTH) {
            "Identificador de dispositivo no válido"
        }
        require(displayName.isNotBlank()) { "El nombre visible no puede estar vacío" }
        require(protocolVersion >= 1) { "La versión de protocolo debe ser >= 1" }
    }
}

/** Carga útil tipada y acotada. Sobrescribe `equals`/`hashCode` porque contiene un array. */
class MessagePayload(
    val contentType: String,
    val bytes: ByteArray,
) {
    init {
        require(CONTENT_TYPE.matches(contentType)) { "contentType no válido: '$contentType'" }
        require(bytes.size <= CommunicationProtocol.MAX_PAYLOAD_BYTES) {
            "La carga útil supera el máximo permitido (${CommunicationProtocol.MAX_PAYLOAD_BYTES} bytes)"
        }
    }

    val sizeBytes: Int get() = bytes.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MessagePayload) return false
        return contentType == other.contentType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * contentType.hashCode() + bytes.contentHashCode()

    override fun toString(): String = "MessagePayload(contentType='$contentType', sizeBytes=${bytes.size})"

    companion object {
        private val CONTENT_TYPE = Regex("^[a-z0-9.+-]+/[a-z0-9.+-]+$")
    }
}

data class MessageEnvelope(
    val id: String,
    val source: PeerDescriptor,
    val target: PeerDescriptor?,
    /** Canal lógico, por ejemplo `sync.state` o `modules.catalog`. */
    val path: String,
    val payload: MessagePayload,
    val createdAtEpochMillis: Long,
    val protocolVersion: Int = CommunicationProtocol.VERSION,
) {
    init {
        require(id.isNotBlank()) { "El identificador del mensaje no puede estar vacío" }
        require(PROTOCOL_PATH.matches(path) && path.length <= CommunicationProtocol.MAX_PATH_LENGTH) {
            "Ruta de mensaje no válida: '$path'"
        }
        require(protocolVersion >= 1) { "La versión de protocolo debe ser >= 1" }
    }

    companion object {
        private val PROTOCOL_PATH = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*$")
    }
}

data class TransportCapabilities(
    val supportsAcknowledgement: Boolean = false,
    val supportsBinaryPayload: Boolean = true,
    val maxPayloadBytes: Int = CommunicationProtocol.MAX_PAYLOAD_BYTES,
    val requiresPhoneRelay: Boolean = false,
)

sealed interface TransportSendResult {
    data object Delivered : TransportSendResult

    data object Queued : TransportSendResult

    data class Failed(val reason: String) : TransportSendResult
}

/**
 * Transporte bidireccional abstracto. Implementaciones futuras: Data Layer de Wear OS,
 * conexión directa a servicios externos y nube.
 */
interface Transport {
    val kind: TransportKind
    val capabilities: TransportCapabilities

    suspend fun discoverPeers(): List<PeerDescriptor>

    suspend fun send(envelope: MessageEnvelope): TransportSendResult

    fun incoming(): Flow<MessageEnvelope>
}

/** Puerto específico para Wear OS Data Layer (reloj <-> teléfono). */
interface WearDataLayerPort : Transport {
    suspend fun isPhoneReachable(): Boolean
}

/** Transporte de peticiones breves que requieren respuesta correlacionada del dispositivo remoto. */
interface RpcTransport : WearDataLayerPort {
    suspend fun request(envelope: MessageEnvelope): MessagePayload
}

/** Puerto de sincronización con la nube (implementación futura). */
interface CloudSyncPort {
    suspend fun push(documentId: String, payload: MessagePayload): TransportSendResult

    suspend fun pull(documentId: String, sinceEpochMillis: Long? = null): MessagePayload?
}

/** Puerto para servicios externos (por ejemplo, un agente de IA o un catálogo de módulos). */
interface ExternalServicePort {
    suspend fun request(endpointId: String, payload: MessagePayload): MessagePayload
}

/** Punto único de envío/recepción para el núcleo y los módulos autorizados. */
interface CommunicationHub {
    val transports: Flow<List<TransportKind>>

    suspend fun send(envelope: MessageEnvelope, preferred: TransportKind? = null): TransportSendResult

    fun incoming(): Flow<MessageEnvelope>
}

/** Petición acotada a un agente de IA externo. */
data class AiAgentRequest(
    val conversationId: String,
    val prompt: MessagePayload,
) {
    init {
        require(conversationId.isNotBlank()) { "El identificador de conversación no puede estar vacío" }
        require(conversationId.length <= CommunicationProtocol.MAX_PEER_ID_LENGTH) {
            "El identificador de conversación es demasiado largo"
        }
    }
}

/**
 * CONTRATO del agente de IA. El núcleo solo ve esta interfaz; la implementación concreta decide el
 * servicio, la autenticación y las políticas. Las credenciales nunca forman parte del contrato ni
 * del APK, y toda acción sensible debe confirmarse explícitamente en la UI.
 */
interface AiAgentPort {
    suspend fun send(request: AiAgentRequest): MessagePayload
}
