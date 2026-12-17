package com.nexo.core.navigation

/**
 * Destinos de la aplicación. Las rutas son estables y se usan como claves de navegación; las
 * features no conocen este tipo (el módulo `:app` conecta cada destino con su pantalla).
 *
 * Flujo principal:
 * - [MODULES] es la portada: lista de módulos instalados/disponibles.
 * - [OPTIONS] concentra el resto de la aplicación (ajustes, diagnóstico, actualizaciones, acerca de).
 */
enum class NexoDestination(val route: String) {
    MODULES("modules"),
    OPTIONS("options"),
    SETTINGS("settings"),
    DIAGNOSTICS("diagnostics"),
    UPDATES("updates"),
    ABOUT("about"),
    HEALTH_DASHBOARD("health/dashboard"),
    HEALTH_HEART_RATE("health/heart_rate"),
    HEALTH_ACTIVITY("health/activity"),
    HEALTH_HISTORY("health/history"),
    HEALTH_INSIGHTS("health/insights"),
    HEALTH_SETTINGS("health/settings"),
    ;

    companion object {
        val START: NexoDestination = MODULES

        fun fromRoute(route: String?): NexoDestination? =
            entries.firstOrNull { it.route == route }
    }
}

/**
 * Abstracción mínima de navegación para el contenedor de la aplicación. La implementación real
 * (en `:app`) envuelve a `NavHostController`; así el núcleo y las features no dependen de
 * bibliotecas de navegación concretas.
 */
interface NexoNavigator {
    fun navigateTo(destination: NexoDestination)

    /** Vuelve atrás si hay historial. Devuelve `false` si ya se estaba en el inicio. */
    fun navigateBack(): Boolean
}
