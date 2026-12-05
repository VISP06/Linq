package com.vishruth.linq.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.vishruth.linq.app.AppService

/** Calls [onAvailable] whenever the default network comes up, so sync can retry at once. */
class AndroidNetworkWatcher(context: Context, private val onAvailable: () -> Unit) : AppService {
    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null

    override suspend fun start() {
        if (callback != null || connectivity == null) return
        val registered = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onAvailable()
        }
        connectivity.registerDefaultNetworkCallback(registered)
        callback = registered
    }

    override fun stop() {
        callback?.let { connectivity?.unregisterNetworkCallback(it) }
        callback = null
    }
}
