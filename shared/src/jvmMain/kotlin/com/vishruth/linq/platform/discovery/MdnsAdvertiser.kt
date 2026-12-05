package com.vishruth.linq.platform.discovery

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.net.discovery.MdnsContract
import com.vishruth.linq.platform.AdvertiserState
import com.vishruth.linq.platform.DiscoveryAdvertiser
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Announces the desktop server as `_linq._tcp` on every usable local address, with the TXT contract of
 * [MdnsContract] (version, server id, name; never a token or PIN). It follows the "Let my phone find this laptop"
 * switch ([enabled]), the server port ([serverState]), the address set ([addresses]) and the laptop name: each
 * change unregisters what no longer fits and registers what is new. [refresh] re-announces everything (after a
 * resume from sleep). [stop] closes all registrations on a background thread, waiting at most [closeTimeoutMillis].
 */
class MdnsAdvertiser(
    private val enabled: Flow<Boolean>,
    private val serverState: StateFlow<ServerState>,
    private val addresses: StateFlow<List<String>>,
    private val laptopName: Flow<String>,
    private val serverId: Flow<String>,
    private val registrar: MdnsRegistrar,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val closeTimeoutMillis: Long = CLOSE_TIMEOUT_MILLIS,
) : DiscoveryAdvertiser, AppService {
    private data class Spec(val instanceName: String, val port: Int, val txt: Map<String, String>)

    private class Announcement(val spec: Spec, val registration: MdnsRegistration)

    private val mutableState = MutableStateFlow<AdvertiserState>(AdvertiserState.Off)
    override val state: StateFlow<AdvertiserState> = mutableState.asStateFlow()

    private val refreshes = MutableStateFlow(0)
    private val active = mutableMapOf<String, Announcement>()
    private var job: Job? = null

    override suspend fun start() {
        if (job != null) return
        job = scope.launch {
            combine(enabled, serverState, addresses, laptopName, serverId) { on, server, addressList, name, id ->
                val port = (server as? ServerState.Running)?.port
                if (!on || port == null) null else addressList to Spec(MdnsContract.instanceName(name), port, MdnsContract.txt(id, name))
            }.combine(refreshes) { desired, generation -> desired to generation }
                .collectLatest { (desired, generation) -> apply(desired?.first.orEmpty(), desired?.second, generation) }
        }
    }

    /** Unregisters and announces again on all addresses. */
    fun refresh() {
        refreshes.value += 1
    }

    private var appliedGeneration = 0

    private suspend fun apply(wanted: List<String>, spec: Spec?, generation: Int) = withContext(dispatcher) {
        val forceAll = generation != appliedGeneration
        appliedGeneration = generation
        val stale = active.filter { (address, announcement) -> forceAll || spec == null || address !in wanted || announcement.spec != spec }
        stale.forEach { (address, announcement) ->
            active.remove(address)
            close(announcement.registration)
        }
        if (spec == null) {
            mutableState.value = AdvertiserState.Off
            return@withContext
        }
        var lastError: String? = null
        for (address in wanted.filter { it !in active }) {
            try {
                val registration = registrar.register(address, spec.instanceName, spec.port, spec.txt)
                if (!isActive) {
                    // Stopped or superseded while JmDNS was starting: do not leave it announced.
                    close(registration)
                    return@withContext
                }
                active[address] = Announcement(spec, registration)
                logger.info(TAG, "Announced on $address port ${spec.port}")
            } catch (e: Exception) {
                lastError = e::class.simpleName ?: "error"
                logger.warn(TAG, "Could not announce on $address: $lastError")
            }
        }
        mutableState.value = when {
            active.isNotEmpty() -> AdvertiserState.Advertising(wanted.filter { it in active })
            wanted.isEmpty() -> AdvertiserState.Failed(NO_ADDRESS)
            else -> AdvertiserState.Failed(lastError ?: "error")
        }
    }

    private fun close(registration: MdnsRegistration) {
        runCatching { registration.close() }
    }

    override fun stop() {
        job?.cancel()
        job = null
        val all = active.values.map { it.registration }
        active.clear()
        mutableState.value = AdvertiserState.Off
        if (all.isEmpty()) return
        val closer = thread(name = "linq-mdns-close", isDaemon = true) { all.forEach(::close) }
        closer.join(closeTimeoutMillis)
        if (closer.isAlive) logger.warn(TAG, "mDNS did not close within ${closeTimeoutMillis} ms, continuing")
    }

    companion object {
        const val CLOSE_TIMEOUT_MILLIS = 3_000L
        const val NO_ADDRESS = "no private network address"
        private const val TAG = "Mdns"
    }
}
