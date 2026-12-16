package com.nexo.core.communication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CommunicationContractsTest {

    private val watch = PeerDescriptor("watch-1", PeerKind.WATCH, "Galaxy Watch 6 Classic")
    private val phone = PeerDescriptor("phone-1", PeerKind.PHONE, "Teléfono")

    @Test
    fun `payloads con el mismo contenido son iguales`() {
        val a = MessagePayload("application/json", byteArrayOf(1, 2, 3))
        val b = MessagePayload("application/json", byteArrayOf(1, 2, 3))
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun `payloads con distinto contenido no son iguales`() {
        val a = MessagePayload("application/json", byteArrayOf(1, 2, 3))
        val b = MessagePayload("application/json", byteArrayOf(1, 2, 4))
        val c = MessagePayload("text/plain", byteArrayOf(1, 2, 3))
        assertNotEquals(a, b)
        assertNotEquals(a, c)
    }

    @Test
    fun `envelope valido se construye con protocolo versionado`() {
        val envelope = MessageEnvelope(
            id = "msg-1",
            source = watch,
            target = phone,
            path = "sync.state",
            payload = MessagePayload("application/json", byteArrayOf(42)),
            createdAtEpochMillis = 1_000L,
        )
        assertEquals(CommunicationProtocol.VERSION, envelope.protocolVersion)
        assertEquals("sync.state", envelope.path)
    }

    @Test
    fun `payload superior al maximo es rechazado`() {
        var threw = false
        try {
            MessagePayload("application/octet-stream", ByteArray(CommunicationProtocol.MAX_PAYLOAD_BYTES + 1))
        } catch (expected: IllegalArgumentException) {
            threw = true
        }
        assertEquals(true, threw)
    }

    @Test
    fun `ruta de mensaje invalida es rechazada`() {
        listOf("", "Sync", "sync..state", "/sync", "sync/state").forEach { path ->
            var threw = false
            try {
                MessageEnvelope(
                    id = "msg-1",
                    source = watch,
                    target = null,
                    path = path,
                    payload = MessagePayload("text/plain", byteArrayOf()),
                    createdAtEpochMillis = 1L,
                )
            } catch (expected: IllegalArgumentException) {
                threw = true
            }
            assertEquals("ruta '$path' debería fallar", true, threw)
        }
    }

    @Test
    fun `peticion al agente de ia exige identificador de conversacion acotado`() {
        val payload = MessagePayload("text/plain", "hola".toByteArray())
        assertEquals("c-1", AiAgentRequest("c-1", payload).conversationId)

        listOf("", "c".repeat(CommunicationProtocol.MAX_PEER_ID_LENGTH + 1)).forEach { id ->
            var threw = false
            try {
                AiAgentRequest(id, payload)
            } catch (expected: IllegalArgumentException) {
                threw = true
            }
            assertEquals("conversación '$id' debería fallar", true, threw)
        }
    }
}
