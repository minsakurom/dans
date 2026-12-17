package com.nexo.wearable

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable

/** Par remoto conectado reportado por `NodeClient`, sin interpretación de dominio. */
internal data class WearablePeer(val id: String, val displayName: String)

/**
 * Frontera entre [WearableDataLayerTransport] y Google Play Services.
 *
 * Permite probar el transporte (rutas, límites, destinos desconectados, respuestas) sin GMS
 * ni un dispositivo Wear.
 */
internal interface WearableGateway {

    /** `true` solo si Google Play Services está disponible en este dispositivo. */
    suspend fun isGmsAvailable(): Boolean

    /** Pares actualmente conectados según `NodeClient.getConnectedNodes()`. */
    suspend fun connectedPeers(): List<WearablePeer>

    /**
     * Petición RPC viva a través de `MessageClient.sendRequest`: solo devuelve bytes cuando el
     * remoto responde. Lanza excepción si no hay respuesta (sin encolado offline).
     */
    suspend fun request(wirePath: String, targetId: String, payload: ByteArray): ByteArray

    /**
     * Registra un escucha vivo de `MessageClient.addListener`. El [AutoCloseable] devuelto
     * retira el escucha (recurso que [WearableDataLayerTransport.close] debe liberar).
     */
    fun addMessageListener(
        onMessage: (sourceNodeId: String, wirePath: String, payload: ByteArray) -> Unit,
    ): AutoCloseable
}

/** Implementación real sobre Google Play Services. */
internal class GmsWearableGateway(context: Context) : WearableGateway {

    private val appContext: Context = context.applicationContext

    override suspend fun isGmsAvailable(): Boolean = try {
        GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS
    } catch (e: Exception) {
        false
    }

    override suspend fun connectedPeers(): List<WearablePeer> {
        val nodes = Wearable.getNodeClient(appContext).connectedNodes.await()
        return nodes.map { node -> WearablePeer(node.id, node.displayName ?: "") }
    }

    override suspend fun request(wirePath: String, targetId: String, payload: ByteArray): ByteArray =
        Wearable.getMessageClient(appContext).sendRequest(wirePath, targetId, payload).await()

    override fun addMessageListener(
        onMessage: (sourceNodeId: String, wirePath: String, payload: ByteArray) -> Unit,
    ): AutoCloseable {
        val client = Wearable.getMessageClient(appContext)
        val listener = MessageClient.OnMessageReceivedListener { event ->
            try {
                onMessage(event.sourceNodeId, event.path, event.data)
            } catch (e: Exception) {
                // Un evento defectuoso no debe tumbar el hilo de callbacks de GMS.
            }
        }
        client.addListener(listener)
            // Si el registro falla (p. ej. GMS ausente), el flujo entrante queda vacío:
            // el envío seguirá rechazándose con un motivo explícito.
            .addOnFailureListener { }
        return AutoCloseable {
            try {
                client.removeListener(listener)
            } catch (e: Exception) {
                // El cierre nunca debe lanzar.
            }
        }
    }
}
