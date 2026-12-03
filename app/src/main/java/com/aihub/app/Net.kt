package com.aihub.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object Net {
    private var appCtx: Context? = null

    fun init(c: Context) {
        appCtx = c.applicationContext
    }

    private val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private fun cm(): ConnectivityManager? =
        appCtx?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun isLocal(url: String): Boolean =
        url.contains("127.0.0.1") || url.contains("localhost") || url.contains("0.0.0.0")

    @Suppress("DEPRECATION")
    private fun nonVpnNetwork(): Network? {
        val m = cm() ?: return null
        for (n in m.allNetworks) {
            val c = m.getNetworkCapabilities(n) ?: continue
            if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ) {
                return n
            }
        }
        return null
    }

    fun client(bypassVpn: Boolean, url: String): OkHttpClient {
        if (!bypassVpn || isLocal(url)) return base
        val net = nonVpnNetwork() ?: return base
        return base.newBuilder()
            .socketFactory(net.socketFactory)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    net.getAllByName(hostname).toList()
            })
            .build()
    }

    fun vpnActive(): Boolean {
        val m = cm() ?: return false
        val n = m.activeNetwork ?: return false
        val c = m.getNetworkCapabilities(n) ?: return false
        return c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    fun online(): Boolean {
        val m = cm() ?: return false
        val n = m.activeNetwork ?: return false
        val c = m.getNetworkCapabilities(n) ?: return false
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
