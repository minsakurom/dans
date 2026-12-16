package com.nexo.core.contracts.version

/**
 * Versión del contrato de módulos de NEXO (`MAYOR.MENOR`).
 *
 * Reglas de compatibilidad:
 * - Un módulo declara la versión **mínima** de API que necesita.
 * - El núcleo solo acepta módulos de la misma versión MAYOR y con MENOR igual o inferior a la
 *   soportada por el host. Un cambio incompatible incrementa MAYOR.
 */
data class ModuleApiVersion(
    val major: Int,
    val minor: Int,
) : Comparable<ModuleApiVersion> {

    init {
        require(major >= 1) { "La versión mayor de la API de módulos debe ser >= 1" }
        require(minor >= 0) { "La versión menor de la API de módulos no puede ser negativa" }
    }

    /** `true` si este host (la versión sobre la que se comprueba) puede ejecutar un módulo que requiere `required`. */
    fun supports(required: ModuleApiVersion): Boolean =
        major == required.major && minor >= required.minor

    override fun compareTo(other: ModuleApiVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor })

    override fun toString(): String = "$major.$minor"

    companion object {
        val CURRENT: ModuleApiVersion = ModuleApiVersion(major = 1, minor = 0)

        private val PATTERN = Regex("""^(\d{1,3})\.(\d{1,3})$""")

        fun parseOrNull(raw: String): ModuleApiVersion? {
            val match = PATTERN.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            if (major < 1) return null
            return ModuleApiVersion(major, minor)
        }

        fun parse(raw: String): ModuleApiVersion =
            parseOrNull(raw) ?: throw IllegalArgumentException("Versión de API de módulos no válida: '$raw'")
    }
}
