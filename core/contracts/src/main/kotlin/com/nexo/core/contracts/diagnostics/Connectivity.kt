package com.nexo.core.contracts.diagnostics

import kotlinx.coroutines.flow.StateFlow

enum class NetworkTransport {
    NONE,
    WIFI,
    CELLULAR,
    ETHERNET,
    BLUETOOTH,
    OTHER,
}

data class ConnectivityState(
    val isConnected: Boolean = false,
    val isInternetValidated: Boolean = false,
    val transport: NetworkTransport = NetworkTransport.NONE,
    val isMetered: Boolean = false,
)

/**
 * Observa la conectividad del reloj. Es opcional para el funcionamiento de NEXO: la aplicación
 * base funciona completamente sin conexión.
 */
interface ConnectivityMonitor {
    val state: StateFlow<ConnectivityState>

    fun refresh()
}
