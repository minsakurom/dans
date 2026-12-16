package com.nexo.core.kernel

import com.nexo.core.contracts.diagnostics.ErrorLogReader
import com.nexo.core.contracts.diagnostics.ErrorRecord
import com.nexo.core.contracts.diagnostics.ErrorReporter
import com.nexo.core.contracts.time.TimeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Registro de errores en memoria, acotado y saneado.
 *
 * - Nunca guarda trazas ni causas encadenadas: solo el mensaje saneado.
 * - Colapsa saltos de línea/espacios y trunca el texto para evitar volcar datos sensibles.
 * - Los errores más recientes aparecen primero.
 * - Puede desactivarse mediante [recordingEnabled] (preferencia `diagnosticsLoggingEnabled`).
 */
class InMemoryErrorLog(
    private val timeProvider: TimeProvider = TimeProvider.SYSTEM,
    private val capacity: Int = DEFAULT_CAPACITY,
    private val recordingEnabled: () -> Boolean = { true },
) : ErrorReporter, ErrorLogReader {

    init {
        require(capacity >= 1) { "La capacidad del registro debe ser >= 1" }
    }

    private val lock = Any()
    private val _errors = MutableStateFlow<List<ErrorRecord>>(emptyList())

    override val errors: StateFlow<List<ErrorRecord>> = _errors.asStateFlow()

    override fun report(source: String, code: String, message: String) {
        if (!recordingEnabled()) return

        val record = ErrorRecord(
            timestampEpochMillis = timeProvider.nowEpochMillis(),
            source = sanitize(source, MAX_SOURCE_LENGTH, FALLBACK_SOURCE),
            code = sanitize(code, MAX_CODE_LENGTH, FALLBACK_CODE),
            message = sanitize(message, MAX_MESSAGE_LENGTH, FALLBACK_MESSAGE),
        )

        synchronized(lock) {
            _errors.value = (listOf(record) + _errors.value).take(capacity)
        }
    }

    fun clear() {
        synchronized(lock) {
            _errors.value = emptyList()
        }
    }

    companion object {
        const val DEFAULT_CAPACITY: Int = 50
        const val MAX_SOURCE_LENGTH: Int = 48
        const val MAX_CODE_LENGTH: Int = 48
        const val MAX_MESSAGE_LENGTH: Int = 300

        private const val FALLBACK_SOURCE = "desconocido"
        private const val FALLBACK_CODE = "ERROR"
        private const val FALLBACK_MESSAGE = "Error sin detalle"
        private val WHITESPACE = Regex("[\\s\\u0000-\\u001F\\u007F]+")

        internal fun sanitize(raw: String, maxLength: Int, fallback: String): String {
            val cleaned = raw.replace(WHITESPACE, " ").trim().take(maxLength)
            return cleaned.ifBlank { fallback }
        }

        internal fun describe(throwable: Throwable): String {
            val raw = throwable.message?.takeIf { it.isNotBlank() } ?: throwable::class.simpleName ?: "Error desconocido"
            return sanitize(raw, 180, "Error desconocido")
        }
    }
}
