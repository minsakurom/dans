package com.nexo.wearable

import android.content.Context
import com.nexo.core.communication.CommunicationProtocol
import com.nexo.core.communication.MessageEnvelope
import com.nexo.core.communication.MessagePayload
import com.nexo.core.communication.PeerDescriptor
import com.nexo.core.communication.PeerKind
import com.nexo.core.communication.RpcTransport
import com.nexo.core.communication.TransportCapabilities
import com.nexo.core.communication.TransportKind
import com.nexo.core.communication.TransportSendResult
import com.nexo.core.communication.WearDataLayerPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Transporte NEXO sobre la Data Layer de Wear OS (reloj <-> teléfono).
 *
 * - [discoverPeers] expone los pares conectados que reporta `NodeClient`.
 * - [incoming] es un flujo vivo de `MessageClient` con las rutas ya mapeadas al contrato
 *   (`/nexo/sync.state` -> `sync.state`); los mensajes malformados se descartan.
 * - [send] y [request] usan `MessageClient.sendRequest`: solo se declaran entregados cuando
 *   llega una respuesta RPC del dispositivo remoto. **No hay cola duradera**: el resultado
 *   [TransportSendResult.Queued] nunca se devuelve y no se promete nada en offline.
 * - Límite real de payload: 100 KiB ([WearablePayloads.MAX_PAYLOAD_BYTES]); por encima se
 *   rechaza sin tocar GMS.
 *
 * Al cerrar ([close]) se libera el escucha de `MessageClient` y se cancela el alcance
 * supervisado de IO. Un fallo aislado de un mensaje entrante nunca detiene el flujo.
 */
class WearableDataLayerTransport internal constructor(
    private val gateway: WearableGateway,
    val localKind: PeerKind,
    val remoteKind: PeerKind,
    dispatcher: CoroutineDispatcher,
) : WearDataLayerPort, RpcTransport, AutoCloseable {

    /** Versión pública: transporte real sobre Google Play Services. */
    constructor(context: Context, localKind: PeerKind, remoteKind: PeerKind) : this(
        gateway = GmsWearableGateway(context),
        localKind = localKind,
        remoteKind = remoteKind,
        dispatcher = Dispatchers.IO,
    )

    override val kind: TransportKind = TransportKind.WEAR_DATA_LAYER

    override val capabilities: TransportCapabilities = TransportCapabilities(
        // Cada envío exige una respuesta RPC del remoto: hay confirmación real.
        supportsAcknowledgement = true,
        supportsBinaryPayload = true,
        maxPayloadBytes = WearablePayloads.MAX_PAYLOAD_BYTES,
        requiresPhoneRelay = false,
    )

    /** Alcance supervisado en IO: procesa eventos entrantes y se cancela en [close]. */
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    /** Búfer vivo sin replay: los eventos se descartan si no hay colector (sin cola duradera). */
    private val incomingEvents = MutableSharedFlow<MessageEnvelope>(
        extraBufferCapacity = INCOMING_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val closed = AtomicBoolean(false)
    private var listenerResource: AutoCloseable? = null

    init {
        listenerResource = try {
            gateway.addMessageListener(::onWireMessage)
        } catch (e: Exception) {
            // Aislado: sin escucha el flujo queda vacío, pero el envío sigue funcionando.
            null
        }
    }

    override suspend fun discoverPeers(): List<PeerDescriptor> {
        if (closed.get()) return emptyList()
        return try {
            if (!gateway.isGmsAvailable()) {
                emptyList()
            } else {
                gateway.connectedPeers().mapNotNull { peer ->
                    toRemoteDescriptor(peer.id, peer.displayName)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    override suspend fun send(envelope: MessageEnvelope): TransportSendResult =
        when (val outcome = executeRpc(envelope)) {
            is RpcOutcome.Delivered -> TransportSendResult.Delivered
            is RpcOutcome.Failed -> TransportSendResult.Failed(outcome.reason)
        }

    override suspend fun request(envelope: MessageEnvelope): MessagePayload =
        when (val outcome = executeRpc(envelope)) {
            is RpcOutcome.Delivered -> MessagePayload(WIRE_CONTENT_TYPE, outcome.response)
            is RpcOutcome.Failed -> throw WearableRpcException(outcome.reason)
        }

    override suspend fun isPhoneReachable(): Boolean {
        if (closed.get()) return false
        return try {
            gateway.isGmsAvailable() && gateway.connectedPeers().isNotEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    override fun incoming(): Flow<MessageEnvelope> = incomingEvents.asSharedFlow()

    /** Libera el escucha de `MessageClient` y cancela el alcance supervisado. Idempotente. */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            listenerResource?.close()
        } catch (e: Exception) {
            // El cierre nunca debe lanzar.
        }
        listenerResource = null
        scope.cancel()
    }

    /**
     * Núcleo de [send] y [request]: valida ruta y payload, exige GMS y un destino conectado, y
     * solo declara éxito cuando el remoto responde. La cancelación del llamador se propaga.
     */
    private suspend fun executeRpc(envelope: MessageEnvelope): RpcOutcome {
        if (closed.get()) return RpcOutcome.Failed("el transporte está cerrado")

        val wirePath = WearablePaths.toWireOrNull(envelope.path)
            ?: return RpcOutcome.Failed("ruta inválida para la Data Layer: '${envelope.path}'")

        WearablePayloads.rejectionReason(envelope.payload.bytes)?.let { return RpcOutcome.Failed(it) }

        if (!gateway.isGmsAvailable()) {
            return RpcOutcome.Failed("Google Play Services no está disponible en este dispositivo")
        }

        val peers = try {
            gateway.connectedPeers()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return RpcOutcome.Failed(
                "no se pudieron consultar los pares conectados: " +
                    (e.message ?: e.javaClass.simpleName),
            )
        }

        val targetId = when (val explicitTarget = envelope.target?.id) {
            null -> when {
                peers.isEmpty() -> return RpcOutcome.Failed("no hay pares conectados")
                peers.size > 1 -> return RpcOutcome.Failed(
                    "hay ${peers.size} pares conectados; se requiere un destino explícito",
                )
                else -> peers[0].id
            }
            else -> {
                if (peers.none { it.id == explicitTarget }) {
                    return RpcOutcome.Failed("el destino '$explicitTarget' no está conectado")
                }
                explicitTarget
            }
        }

        val response = try {
            gateway.request(wirePath, targetId, envelope.payload.bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: WearableRpcException) {
            return RpcOutcome.Failed(e.reason)
        } catch (e: Exception) {
            return RpcOutcome.Failed(
                "sin respuesta del dispositivo remoto: " + (e.message ?: e.javaClass.simpleName),
            )
        }

        WearablePayloads.rejectionReason(response)?.let {
            return RpcOutcome.Failed("respuesta inválida: $it")
        }
        return RpcOutcome.Delivered(response)
    }

    /** Traduce un mensaje vivo de `MessageClient` a un [MessageEnvelope] del contrato. */
    private fun onWireMessage(sourceNodeId: String, wirePath: String, payload: ByteArray) {
        if (closed.get()) return
        scope.launch {
            try {
                val path = WearablePaths.fromWireOrNull(wirePath) ?: return@launch
                if (WearablePayloads.rejectionReason(payload) != null) return@launch
                val source = toRemoteDescriptor(sourceNodeId, sourceNodeId) ?: return@launch
                incomingEvents.emit(
                    MessageEnvelope(
                        id = UUID.randomUUID().toString(),
                        source = source,
                        target = null,
                        path = path,
                        payload = MessagePayload(WIRE_CONTENT_TYPE, payload),
                        createdAtEpochMillis = System.currentTimeMillis(),
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Un mensaje defectuoso se descarta; el flujo sigue vivo.
            }
        }
    }

    /** Descriptor del par remoto; `null` si el identificador no es utilizable. */
    private fun toRemoteDescriptor(id: String, displayName: String): PeerDescriptor? {
        val peerId = id.trim()
        if (peerId.isEmpty() || peerId.length > CommunicationProtocol.MAX_PEER_ID_LENGTH) return null
        val visibleName = displayName.trim().ifEmpty { peerId }
        return try {
            PeerDescriptor(peerId, remoteKind, visibleName)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private sealed interface RpcOutcome {
        data class Delivered(val response: ByteArray) : RpcOutcome
        data class Failed(val reason: String) : RpcOutcome
    }

    companion object {
        /** Tamaño del búfer del flujo entrante; los excedentes se descartan (sin cola duradera). */
        private const val INCOMING_BUFFER_CAPACITY = 64

        /** Content-Type sintético: la Data Layer solo transporta bytes. */
        private const val WIRE_CONTENT_TYPE = "application/octet-stream"
    }
}
