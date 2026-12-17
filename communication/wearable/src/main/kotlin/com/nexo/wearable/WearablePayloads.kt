package com.nexo.wearable

/**
 * Validación de cargas útiles para la Data Layer de Wear OS.
 *
 * La Data Layer limita cada mensaje a 100 KiB: cualquier intento de enviar o responder por
 * encima de ese límite se rechaza con un motivo honesto antes de tocar Google Play Services.
 */
internal object WearablePayloads {

    /** Límite real de un mensaje de la Data Layer (100 KiB). */
    const val MAX_PAYLOAD_BYTES: Int = 100 * 1024

    /** `null` si el payload es válido; en otro caso, el motivo del rechazo. */
    fun rejectionReason(payload: ByteArray?): String? = when {
        payload == null -> "la carga útil es nula"
        payload.size > MAX_PAYLOAD_BYTES ->
            "la carga útil supera el máximo de la Data Layer " +
                "($MAX_PAYLOAD_BYTES bytes): ${payload.size} bytes"
        else -> null
    }
}
