package com.nexo.core.diagnostics

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.nexo.core.contracts.diagnostics.ConnectivityMonitor
import com.nexo.core.contracts.diagnostics.ConnectivityState
import com.nexo.core.contracts.diagnostics.NetworkTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitor de conectividad basado en [ConnectivityManager].
 *
 * - Solo consulta el estado de la red; no abre conexiones ni realiza tráfico.
 * - Requiere el permiso `ACCESS_NETWORK_STATE` (permiso normal, sin diálogo al usuario).
 * - Tolera la ausencia del servicio o del permiso: en ese caso informa "sin conexión" en vez
 *   de fallar. NEXO funciona completamente sin conexión.
 *
 * El permiso `ACCESS_NETWORK_STATE` lo declara la aplicación final en su manifiesto. Aquí se
 * silencia la comprobación de lint porque todas las llamadas están protegidas con `try/catch` y
 * el monitor degrada a "sin conexión" si el permiso no está concedido.
 */
@SuppressLint("MissingPermission")
class AndroidConnectivityMonitor(context: Context) : ConnectivityMonitor {

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val _state = MutableStateFlow(readCurrentState())
    override val state: StateFlow<ConnectivityState> = _state.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateFromSystem()
        }

        override fun onLost(network: Network) {
            updateFromSystem()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            updateFromSystem()
        }
    }

    init {
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            // Sin permiso o sin servicio de conectividad: el monitor queda en modo "sin conexión".
            _state.value = ConnectivityState()
        }
    }

    override fun refresh() {
        _state.value = readCurrentState()
    }

    private fun updateFromSystem() {
        _state.value = readCurrentState()
    }

    private fun readCurrentState(): ConnectivityState {
        val manager = connectivityManager ?: return ConnectivityState()
        return try {
            val network = manager.activeNetwork ?: return ConnectivityState()
            val capabilities = manager.getNetworkCapabilities(network) ?: return ConnectivityState()
            mapCapabilities(capabilities)
        } catch (_: SecurityException) {
            ConnectivityState()
        } catch (_: Exception) {
            ConnectivityState()
        }
    }

    private fun mapCapabilities(capabilities: NetworkCapabilities): ConnectivityState {
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return ConnectivityState()
        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> NetworkTransport.BLUETOOTH
            else -> NetworkTransport.OTHER
        }
        return ConnectivityState(
            isConnected = true,
            isInternetValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            transport = transport,
            isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
        )
    }
}
