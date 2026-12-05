package com.vishruth.linq.net.client

import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.net.discovery.DiscoveredServer
import com.vishruth.linq.net.discovery.DiscoveryService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.withTimeoutOrNull

/** What a search for the paired laptop found. [sawWrongServer] is true when a candidate failed `/verify`. */
data class FindResult(val info: PairingInfo?, val sawWrongServer: Boolean = false)

/**
 * Looks for the paired laptop at a new address, in the engine's order after the saved host failed: the port scan
 * on the saved host ([portScanner]), then mDNS ([discovery], for at most [discoveryWindowMillis]). Every new
 * address must pass `/verify` before it is returned; a candidate that fails is skipped for the rest of the search.
 * Nothing is saved here.
 */
class LaptopFinder(
    private val apiFactory: LinqApiFactory,
    private val portScanner: PortScanner,
    private val discovery: DiscoveryService?,
    private val discoveryWindowMillis: Long = DISCOVERY_WINDOW_MILLIS,
) {
    val canDiscover: Boolean get() = discovery != null

    suspend fun scanPorts(info: PairingInfo, deviceId: String): PairingInfo? = portScanner.relocate(info, deviceId) {}

    /**
     * Runs discovery until a verified candidate appears or the window ends. With a known server id only servers
     * announcing that id are tried; with an unknown id (old pairing) only when exactly one Linq server is visible.
     */
    suspend fun discover(info: PairingInfo, deviceId: String): FindResult {
        val service = discovery ?: return FindResult(null)
        val tried = mutableSetOf<Pair<String, Int>>()
        var sawWrongServer = false
        service.start()
        try {
            val found = withTimeoutOrNull(discoveryWindowMillis) {
                service.servers.transform { visible ->
                    for (candidate in candidatesFor(info, visible)) {
                        val key = candidate.host to candidate.port
                        if (!tried.add(key)) continue
                        when (verify(candidate, info, deviceId)) {
                            VerifyResult.Verified -> {
                                emit(info.copy(host = candidate.host, port = candidate.port))
                                return@transform
                            }
                            VerifyResult.WrongServer -> sawWrongServer = true
                            VerifyResult.Unreachable -> Unit
                        }
                    }
                }.first()
            }
            return FindResult(found, sawWrongServer)
        } finally {
            service.stop()
        }
    }

    private fun candidatesFor(info: PairingInfo, visible: List<DiscoveredServer>): List<DiscoveredServer> {
        val id = info.serverId
        if (id != null) return visible.filter { it.serverId == id }
        val ids = visible.map { it.serverId }.distinct()
        return if (ids.size == 1) visible else emptyList()
    }

    private suspend fun verify(candidate: DiscoveredServer, info: PairingInfo, deviceId: String): VerifyResult =
        apiFactory.create(ServerAddress(candidate.host, candidate.port), token = null).verifyServer(deviceId, info.token)

    companion object {
        const val DISCOVERY_WINDOW_MILLIS = 60_000L
    }
}
