package com.vishruth.linq.net.discovery

import kotlinx.coroutines.flow.StateFlow

/** A Linq laptop seen on the local network. Nothing here is trusted until `/verify` succeeds. */
data class DiscoveredServer(
    val serverId: String,
    val name: String,
    val host: String,
    val port: Int,
    val version: String,
)

/** Finds Linq laptops on the local network (mDNS on Android). Discovery costs battery: start it only when needed. */
interface DiscoveryService {
    /**
     * The laptops seen since [start], one entry per announced service. Two entries may claim the same server id (a
     * second network, or an impostor): callers must verify each one.
     */
    val servers: StateFlow<List<DiscoveredServer>>

    fun start()

    /** Stops discovery and clears [servers]. */
    fun stop()
}
