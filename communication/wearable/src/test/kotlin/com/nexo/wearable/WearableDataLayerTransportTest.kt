package com.nexo.wearable

import com.nexo.core.communication.MessageEnvelope
import com.nexo.core.communication.MessagePayload
import com.nexo.core.communication.PeerDescriptor
import com.nexo.core.communication.PeerKind
import com.nexo.core.communication.TransportSendResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * Pruebas del transporte con un gateway falso: verifican mapeo de rutas/payloads, rechazos
 * honestos (GMS ausente, destino desconectado, payload > 100 KiB) y que la entrega solo se
 * declara cuando llega la respuesta RPC.
 */
class WearableDataLayerTransportTest {

    private class FakeGateway(
        var gmsAvailable: Boolean = true,
        var peers: List<WearablePeer> = listOf(WearablePeer("phone-1", "Teléfono")),
        var response: ByteArray = "ok".toByteArray(),
        var requestError: Exception? = null,
    ) : WearableGateway {

        var requestCount: Int = 0
            private set
        var lastWirePath: String? = null
            private set
        var lastTargetId: String? = null
            private set
        var lastPayload: ByteArray? = null
            private set
        var listenerClosed: Boolean = false
            private set

        private var onMessage: ((String, String, ByteArray) -> Unit)? = null

        override suspend fun isGmsAvailable(): Boolean = gmsAvailable

        override suspend fun connectedPeers(): List<WearablePeer> = peers

        override suspend fun request(wirePath: String, targetId: String, payload: ByteArray): ByteArray {
            requestCount++
            lastWirePath = wirePath
            lastTargetId = targetId
            lastPayload = payload
            requestError?.let { throw it }
            return response
        }

        override fun addMessageListener(
            onMessage: (sourceNodeId: String, wirePath: String, payload: ByteArray) -> Unit,
        ): AutoCloseable {
            this.onMessage = onMessage
            return AutoCloseable { listenerClosed = true }
        }

        fun emit(sourceNodeId: String, wirePath: String, payload: ByteArray) {
            onMessage?.invoke(sourceNodeId, wirePath, payload)
        }
    }

    private fun envelope(
        path: String = "sync.state",
        payload: ByteArray = byteArrayOf(1, 2, 3),
        target: PeerDescriptor? = PeerDescriptor("phone-1", PeerKind.PHONE, "Teléfono"),
    ) = MessageEnvelope(
        id = UUID.randomUUID().toString(),
        source = PeerDescriptor("watch-1", PeerKind.WATCH, "Reloj"),
        target = target,
        path = path,
        payload = MessagePayload("application/json", payload),
        createdAtEpochMillis = 1_000L,
    )

    private fun transport(gateway: FakeGateway, dispatcher: TestDispatcher) =
        WearableDataLayerTransport(
            gateway = gateway,
            localKind = PeerKind.WATCH,
            remoteKind = PeerKind.PHONE,
            dispatcher = dispatcher,
        )

    @Test
    fun `send entrega solo cuando llega la respuesta rpc y mapea la ruta`() = runTest {
        val gateway = FakeGateway()
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val result = subject.send(envelope())

            assertEquals(TransportSendResult.Delivered, result)
            assertEquals(1, gateway.requestCount)
            assertEquals("/nexo/sync.state", gateway.lastWirePath)
            assertEquals("phone-1", gateway.lastTargetId)
            assertArrayEquals(byteArrayOf(1, 2, 3), gateway.lastPayload)
        } finally {
            subject.close()
        }
    }

    @Test
    fun `sin respuesta rpc nunca declara entrega ni encolado`() = runTest {
        val gateway = FakeGateway(requestError = RuntimeException("sin canal con el remoto"))
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val result = subject.send(envelope())

            assertTrue("esperaba fallo, llegó $result", result is TransportSendResult.Failed)
            assertFalse(result is TransportSendResult.Queued)
            assertTrue((result as TransportSendResult.Failed).reason.contains("sin canal"))
        } finally {
            subject.close()
        }
    }

    @Test
    fun `payload sobre 100 KiB se rechaza sin tocar gms`() = runTest {
        val gateway = FakeGateway()
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val oversized = ByteArray(WearablePayloads.MAX_PAYLOAD_BYTES + 1)
            val result = subject.send(envelope(payload = oversized))

            assertTrue(result is TransportSendResult.Failed)
            assertEquals(0, gateway.requestCount)
        } finally {
            subject.close()
        }
    }

    @Test
    fun `gms no disponible se rechaza con motivo claro`() = runTest {
        val gateway = FakeGateway(gmsAvailable = false)
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val result = subject.send(envelope())

            assertTrue(result is TransportSendResult.Failed)
            assertTrue((result as TransportSendResult.Failed).reason.contains("Google Play Services"))
            assertEquals(0, gateway.requestCount)
        } finally {
            subject.close()
        }
    }

    @Test
    fun `destino desconectado se rechaza sin enviar`() = runTest {
        val gateway = FakeGateway(peers = listOf(WearablePeer("phone-2", "Otro")))
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val result = subject.send(envelope(target = PeerDescriptor("phone-1", PeerKind.PHONE, "Teléfono")))

            assertTrue(result is TransportSendResult.Failed)
            assertTrue((result as TransportSendResult.Failed).reason.contains("phone-1"))
            assertEquals(0, gateway.requestCount)
        } finally {
            subject.close()
        }
    }

    @Test
    fun `sin destino explicito usa el unico par conectado`() = runTest {
        val gateway = FakeGateway()
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val result = subject.send(envelope(target = null))

            assertEquals(TransportSendResult.Delivered, result)
            assertEquals("phone-1", gateway.lastTargetId)
        } finally {
            subject.close()
        }
    }

    @Test
    fun `sin destino explicito con varios o ningun par se rechaza`() = runTest {
        val several = FakeGateway(
            peers = listOf(WearablePeer("phone-1", "Uno"), WearablePeer("phone-2", "Dos")),
        )
        val none = FakeGateway(peers = emptyList())
        val subjectSeveral = transport(several, StandardTestDispatcher(testScheduler))
        val subjectNone = transport(none, StandardTestDispatcher(testScheduler))

        try {
            val withSeveral = subjectSeveral.send(envelope(target = null))
            val withNone = subjectNone.send(envelope(target = null))

            assertTrue(withSeveral is TransportSendResult.Failed)
            assertTrue(withNone is TransportSendResult.Failed)
            assertEquals(0, several.requestCount)
            assertEquals(0, none.requestCount)
        } finally {
            subjectSeveral.close()
            subjectNone.close()
        }
    }

    @Test
    fun `descubre pares y descarta identificadores invalidos`() = runTest {
        val gateway = FakeGateway(
            peers = listOf(
                WearablePeer("phone-1", "Teléfono"),
                WearablePeer("", "Sin id"),
                WearablePeer("x".repeat(65), "Demasiado largo"),
                WearablePeer("phone-2", "  "),
            ),
        )
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val peers = subject.discoverPeers()

            assertEquals(2, peers.size)
            assertEquals("phone-1", peers[0].id)
            assertEquals("Teléfono", peers[0].displayName)
            assertEquals("phone-2", peers[1].id)
            // Nombre visible vacío: se usa el identificador.
            assertEquals("phone-2", peers[1].displayName)
            peers.forEach { assertEquals(PeerKind.PHONE, it.kind) }
        } finally {
            subject.close()
        }
    }

    @Test
    fun `descubrimiento sin gms devuelve vacio`() = runTest {
        val gateway = FakeGateway(gmsAvailable = false)
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            assertTrue(subject.discoverPeers().isEmpty())
            assertFalse(subject.isPhoneReachable())
        } finally {
            subject.close()
        }
    }

    @Test
    fun `alcanzabilidad refleja gms y pares conectados`() = runTest {
        val reachable = FakeGateway()
        val disconnected = FakeGateway(peers = emptyList())
        val subjectReachable = transport(reachable, StandardTestDispatcher(testScheduler))
        val subjectDisconnected = transport(disconnected, StandardTestDispatcher(testScheduler))

        try {
            assertTrue(subjectReachable.isPhoneReachable())
            assertFalse(subjectDisconnected.isPhoneReachable())
        } finally {
            subjectReachable.close()
            subjectDisconnected.close()
        }
    }

    @Test
    fun `request devuelve la respuesta o lanza fallo honesto`() = runTest {
        val gateway = FakeGateway(response = byteArrayOf(7, 7))
        val failing = FakeGateway(requestError = RuntimeException("remoto sin manejador"))
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))
        val subjectFailing = transport(failing, StandardTestDispatcher(testScheduler))

        try {
            val payload = subject.request(envelope())

            assertArrayEquals(byteArrayOf(7, 7), payload.bytes)
            assertEquals("application/octet-stream", payload.contentType)

            var thrown: WearableRpcException? = null
            try {
                subjectFailing.request(envelope())
            } catch (expected: WearableRpcException) {
                thrown = expected
            }
            assertTrue("esperaba WearableRpcException", thrown != null)
            assertTrue(thrown!!.reason.contains("remoto sin manejador"))
        } finally {
            subject.close()
            subjectFailing.close()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `el flujo entrante mapea rutas y descarta mensajes malformados`() = runTest {
        val gateway = FakeGateway()
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        try {
            val firstEnvelope = async { subject.incoming().first() }
            runCurrent()

            gateway.emit("phone-1", "/nexo/NO_VALIDA", byteArrayOf(1))
            gateway.emit("phone-1", "/otra/ruta", byteArrayOf(2))
            gateway.emit("phone-1", "/nexo/sync.state", byteArrayOf(9))
            runCurrent()

            val received = firstEnvelope.await()
            assertEquals("sync.state", received.path)
            assertEquals("phone-1", received.source.id)
            assertEquals(PeerKind.PHONE, received.source.kind)
            assertArrayEquals(byteArrayOf(9), received.payload.bytes)
            assertEquals("application/octet-stream", received.payload.contentType)
            assertNull(received.target)
        } finally {
            subject.close()
        }
    }

    @Test
    fun `close libera el listener y bloquea el envio`() = runTest {
        val gateway = FakeGateway()
        val subject = transport(gateway, StandardTestDispatcher(testScheduler))

        subject.close()

        assertTrue(gateway.listenerClosed)
        val result = subject.send(envelope())
        assertTrue(result is TransportSendResult.Failed)
        assertEquals(0, gateway.requestCount)
        assertTrue(subject.discoverPeers().isEmpty())
        assertFalse(subject.isPhoneReachable())

        // Idempotente: cerrar dos veces no lanza.
        subject.close()
    }
}
