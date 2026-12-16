package com.nexo.core.contracts.time

/**
 * Fuente de tiempo inyectable para que la lógica del núcleo sea determinista en pruebas.
 */
fun interface TimeProvider {
    fun nowEpochMillis(): Long

    companion object {
        val SYSTEM: TimeProvider = TimeProvider { System.currentTimeMillis() }
    }
}
