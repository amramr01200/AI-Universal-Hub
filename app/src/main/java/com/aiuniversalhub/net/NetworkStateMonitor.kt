package com.aiuniversalhub.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper

/**
 * Observes validated internet connectivity and VPN transport changes.
 * It does not enable/disable VPNs or inspect traffic.
 */
class NetworkStateMonitor(context: Context) {
    data class State(
        val hasInternet: Boolean,
        val validated: Boolean,
        val usingVpn: Boolean,
        val transports: Set<String>
    )

    fun interface Listener {
        fun onNetworkStateChanged(state: State)
    }

    private val manager = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var callback: ConnectivityManager.NetworkCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Synchronized
    fun start(listener: Listener) {
        stop()
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = publish(listener)
            override fun onLost(network: Network) = publish(listener)
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = publish(listener)
        }
        callback = networkCallback
        try {
            manager.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                networkCallback
            )
        } catch (error: Exception) {
            callback = null
            throw error
        }
        publish(listener)
    }

    @Synchronized
    fun stop() {
        callback?.let { registered ->
            try { manager.unregisterNetworkCallback(registered) } catch (_: Exception) { }
        }
        callback = null
    }

    private fun publish(listener: Listener) {
        val active = manager.activeNetwork
        val caps = active?.let(manager::getNetworkCapabilities)
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val transports = buildSet {
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add("wifi")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add("cellular")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add("ethernet")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) == true) add("bluetooth")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add("vpn")
        }
        val state = State(hasInternet, validated, "vpn" in transports, transports)
        mainHandler.post { listener.onNetworkStateChanged(state) }
    }
}
