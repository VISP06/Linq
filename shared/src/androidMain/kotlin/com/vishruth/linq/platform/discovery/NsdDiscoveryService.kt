package com.vishruth.linq.platform.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.net.discovery.DiscoveredServer
import com.vishruth.linq.net.discovery.DiscoveryService
import com.vishruth.linq.net.discovery.LocalNetwork
import com.vishruth.linq.net.discovery.MdnsContract
import com.vishruth.linq.net.discovery.ResolvedService
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * mDNS discovery of `_linq._tcp` with [NsdManager]. Resolving uses `registerServiceInfoCallback` on Android 14+
 * and the older `resolveService` below that, one at a time (the old API fails with `FAILURE_ALREADY_ACTIVE`
 * otherwise), retried with a short backoff. Records are validated with [MdnsContract.parse], which picks the
 * address with the phone's current networks. [canUse] gates it (the local network permission on Android 17+).
 * Locks are only held for short map updates, never while calling into NSD.
 */
class NsdDiscoveryService(
    context: Context,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val canUse: () -> Boolean = { true },
) : DiscoveryService {
    private val appContext = context.applicationContext
    private val nsd: NsdManager? = appContext.getSystemService(NsdManager::class.java)
    private val connectivity: ConnectivityManager? = appContext.getSystemService(ConnectivityManager::class.java)
    private val callbackExecutor: Executor = Executors.newSingleThreadExecutor()
    private val lock = Any()

    private val mutableServers = MutableStateFlow<List<DiscoveredServer>>(emptyList())
    override val servers: StateFlow<List<DiscoveredServer>> = mutableServers.asStateFlow()

    private var listener: NsdManager.DiscoveryListener? = null
    private val found = mutableMapOf<String, DiscoveredServer>()
    private val infoCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    override fun start() {
        val manager = nsd ?: return
        if (!canUse()) {
            logger.info(TAG, "Discovery skipped: no local network access")
            return
        }
        val created = synchronized(lock) {
            if (listener != null) return
            discoveryListener().also { listener = it }
        }
        try {
            manager.discoverServices(MdnsContract.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, created)
        } catch (e: IllegalArgumentException) {
            logger.warn(TAG, "Discovery could not start: ${e::class.simpleName}")
            synchronized(lock) { listener = null }
        }
    }

    override fun stop() {
        val manager = nsd ?: return
        val (active, callbacks) = synchronized(lock) {
            val current = listener
            listener = null
            val registered = infoCallbacks.values.toList()
            infoCallbacks.clear()
            found.clear()
            resolveQueue.clear()
            current to registered
        }
        mutableServers.value = emptyList()
        active?.let { runCatching { manager.stopServiceDiscovery(it) } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            callbacks.forEach { runCatching { manager.unregisterServiceInfoCallback(it) } }
        }
    }

    private fun discoveryListener() = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) = logger.info(TAG, "Discovery started")

        override fun onDiscoveryStopped(serviceType: String) = logger.info(TAG, "Discovery stopped")

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            logger.warn(TAG, "Discovery failed to start: $errorCode")
            synchronized(lock) { if (listener === this) listener = null }
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = logger.warn(TAG, "Discovery failed to stop: $errorCode")

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) watch(serviceInfo) else enqueueResolve(serviceInfo)
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            remove(serviceInfo.serviceName)
        }
    }

    /** Android 14+: one callback per service, which also reports address changes and loss. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun watch(serviceInfo: NsdServiceInfo) {
        val manager = nsd ?: return
        val name = serviceInfo.serviceName
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = logger.warn(TAG, "Resolve failed: $errorCode")

            override fun onServiceUpdated(info: NsdServiceInfo) = publish(name, info, info.hostAddresses)

            override fun onServiceLost() = remove(name)

            override fun onServiceInfoCallbackUnregistered() = Unit
        }
        synchronized(lock) {
            if (listener == null || name in infoCallbacks) return
            infoCallbacks[name] = callback
        }
        try {
            manager.registerServiceInfoCallback(serviceInfo, callbackExecutor, callback)
        } catch (e: IllegalArgumentException) {
            logger.warn(TAG, "Resolve could not start: ${e::class.simpleName}")
            synchronized(lock) { infoCallbacks.remove(name) }
        }
    }

    private fun enqueueResolve(serviceInfo: NsdServiceInfo) {
        synchronized(lock) {
            if (listener == null) return
            resolveQueue.addLast(serviceInfo)
        }
        resolveNext()
    }

    /** Below Android 14 only one resolve may run at a time. */
    private fun resolveNext(attempt: Int = 0) {
        val next = synchronized(lock) {
            if (resolving || listener == null) return
            resolveQueue.removeFirstOrNull()?.also { resolving = true }
        } ?: return
        resolveLegacy(next, attempt)
    }

    // The old API is the only one below Android 14 (resolveService and NsdServiceInfo.host are deprecated in 34).
    @Suppress("DEPRECATION")
    private fun resolveLegacy(serviceInfo: NsdServiceInfo, attempt: Int) {
        val manager = nsd ?: return
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                synchronized(lock) { resolving = false }
                if (errorCode == NsdManager.FAILURE_ALREADY_ACTIVE && attempt < MAX_RESOLVE_RETRIES) {
                    scope.launch {
                        delay(RESOLVE_RETRY_MILLIS * (attempt + 1))
                        synchronized(lock) { resolveQueue.addFirst(serviceInfo) }
                        resolveNext(attempt + 1)
                    }
                } else {
                    logger.warn(TAG, "Resolve failed: $errorCode")
                    resolveNext()
                }
            }

            override fun onServiceResolved(info: NsdServiceInfo) {
                synchronized(lock) { resolving = false }
                publish(serviceInfo.serviceName, info, listOfNotNull(info.host))
                resolveNext()
            }
        }
        try {
            manager.resolveService(serviceInfo, listener)
        } catch (e: IllegalArgumentException) {
            logger.warn(TAG, "Resolve could not start: ${e::class.simpleName}")
            synchronized(lock) { resolving = false }
        }
    }

    private fun publish(name: String, info: NsdServiceInfo, addresses: List<InetAddress>) {
        val txt = info.attributes.mapValues { (_, value) -> value?.decodeToString().orEmpty() }
        val resolved = ResolvedService(name, addresses.mapNotNull { it.hostAddress }, info.port, txt)
        val server = MdnsContract.parse(resolved, phoneNetworks())
        synchronized(lock) {
            if (listener == null) return
            if (server == null) found.remove(name) else found[name] = server
            mutableServers.value = found.values.toList()
        }
    }

    private fun remove(name: String) {
        synchronized(lock) {
            found.remove(name)
            mutableServers.value = found.values.toList()
        }
    }

    /** The IPv4 networks of the active connection, for picking the laptop's address on the same subnet. */
    private fun phoneNetworks(): List<LocalNetwork> {
        val manager = connectivity ?: return emptyList()
        val links = manager.getLinkProperties(manager.activeNetwork) ?: return emptyList()
        return links.linkAddresses
            .filter { it.address is Inet4Address }
            .mapNotNull { link -> link.address.hostAddress?.let { LocalNetwork(it, link.prefixLength) } }
    }

    private companion object {
        const val TAG = "Nsd"
        const val MAX_RESOLVE_RETRIES = 5
        const val RESOLVE_RETRY_MILLIS = 250L
    }
}
