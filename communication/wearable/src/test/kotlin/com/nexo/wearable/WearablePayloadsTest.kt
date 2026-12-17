package com.nexo.wearable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearablePayloadsTest {

    @Test
    fun `payload nulo se rechaza con motivo`() {
        assertNotNull(WearablePayloads.rejectionReason(null))
    }

    @Test
    fun `payload vacio y payload en el limite se aceptan`() {
        assertNull(WearablePayloads.rejectionReason(ByteArray(0)))
        assertNull(WearablePayloads.rejectionReason(ByteArray(WearablePayloads.MAX_PAYLOAD_BYTES)))
    }

    @Test
    fun `payload sobre el limite de la data layer se rechaza con motivo honesto`() {
        val oversized = ByteArray(WearablePayloads.MAX_PAYLOAD_BYTES + 1)

        val reason = WearablePayloads.rejectionReason(oversized)

        assertNotNull(reason)
        assertTrue(reason!!.contains(WearablePayloads.MAX_PAYLOAD_BYTES.toString()))
        assertTrue(reason.contains(oversized.size.toString()))
    }

    @Test
    fun `el limite real de la data layer es de 100 KiB`() {
        // MessagePayload del contrato admite hasta 256 KiB, pero la Data Layer solo 100 KiB.
        assertEquals(100 * 1024, WearablePayloads.MAX_PAYLOAD_BYTES)
        assertTrue(
            WearablePayloads.MAX_PAYLOAD_BYTES <
                com.nexo.core.communication.CommunicationProtocol.MAX_PAYLOAD_BYTES,
        )
    }
}
