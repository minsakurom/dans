package com.nexo.core.contracts.version

/**
 * Versión semántica `MAYOR.MENOR.PARCHE` usada por el núcleo, los módulos y el sistema de
 * actualizaciones. Es un tipo puro (sin dependencias de Android) para poder reutilizarlo en
 * cualquier capa.
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemanticVersion> {

    init {
        require(major >= 0 && minor >= 0 && patch >= 0) {
            "Los componentes de la versión no pueden ser negativos"
        }
    }

    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    fun isNewerThan(other: SemanticVersion): Boolean = this > other

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("""^(\d{1,5})\.(\d{1,5})\.(\d{1,5})$""")

        /** Devuelve `null` si el texto no tiene el formato `MAYOR.MENOR.PARCHE`. */
        fun parseOrNull(raw: String): SemanticVersion? {
            val match = PATTERN.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            return SemanticVersion(major, minor, patch)
        }

        fun parse(raw: String): SemanticVersion =
            parseOrNull(raw) ?: throw IllegalArgumentException("Versión semántica no válida: '$raw'")
    }
}
