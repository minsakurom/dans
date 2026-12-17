package com.nexo.wearable

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Ejecuta el callback en el hilo que completa la tarea, sin depender del Looper principal. */
private val DIRECT_EXECUTOR = Executor { runnable -> runnable.run() }

/**
 * Convierte una [Task] de Google Play Services en una suspensión.
 *
 * Aislamiento de cancelación: si la corrutina que espera se cancela, la tarea de GMS puede seguir
 * en ejecución, pero su resultado ya no se entrega y nunca se reactiva una corrutina cancelada.
 */
internal suspend fun <T> Task<T>.await(): T {
    if (isComplete) {
        if (isSuccessful) {
            val value = getResult()
                ?: throw IllegalStateException("Google Play Services devolvió un resultado nulo")
            return value
        }
        if (isCanceled) {
            throw IllegalStateException("Google Play Services canceló la operación")
        }
        throw exception ?: IllegalStateException("Google Play Services terminó la operación sin resultado")
    }

    return suspendCancellableCoroutine { continuation ->
        addOnSuccessListener(DIRECT_EXECUTOR) { value ->
            if (!continuation.isActive) return@addOnSuccessListener
            if (value == null) {
                continuation.resumeWithException(
                    IllegalStateException("Google Play Services devolvió un resultado nulo"),
                )
            } else {
                continuation.resume(value)
            }
        }
        addOnFailureListener(DIRECT_EXECUTOR) { error ->
            if (continuation.isActive) {
                continuation.resumeWithException(
                    error ?: IllegalStateException("Google Play Services falló sin detalle"),
                )
            }
        }
        addOnCanceledListener(DIRECT_EXECUTOR) {
            if (continuation.isActive) {
                continuation.resumeWithException(
                    IllegalStateException("Google Play Services canceló la operación"),
                )
            }
        }
    }
}
