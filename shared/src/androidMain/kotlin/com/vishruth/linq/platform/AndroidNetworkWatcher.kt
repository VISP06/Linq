package com.vishruth.linq.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.vishruth.linq.app.AppService

/**
 * Follows the default network. The first network that comes up calls [onAvailable] (retry at once); a switch to a
 * different network (another Wi-Fi, mobile data) calls [onChanged] (drop the old socket and reconnect); losing the
 * default network with nothing to replace it calls [onLost] (show Offline at once).
 */
class AndroidNetworkWatcher(
    context: Context,
    private val onAvailable: () -> Unit,
    private val onChanged: () -> Unit = onAvailable,
    private val onLost: () -> Unit = {},
) : AppService {
    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var current: Network? = null

    override suspend fun start() {
        if (callback != null || connectivity == null) return
        val registered = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val previous = current
                current = network
                if (previous != null && previous != network) onChanged() else onAvailable()
            }

            override fun onLost(network: Network) {
                if (network == current) {
                    current = null
                    onLost()
                }
            }
        }
        connectivity.registerDefaultNetworkCallback(registered)
        callback = registered
    }

    override fun stop() {
        callback?.let { connectivity?.unregisterNetworkCallback(it) }
        callback = null
        current = null
    }
}
