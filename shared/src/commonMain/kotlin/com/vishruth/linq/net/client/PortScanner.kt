package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Constants
import com.vishruth.linq.data.PairingInfo
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The port-scan fallback: when the saved host stops answering on the saved port, the laptop may have moved to
 * another port of its range (the next free one after a restart). Probes `GET /health` on the ports after the
 * saved one, at most [maxParallel] at a time and [probeTimeoutMillis] each, without any token.
 */
class PortScanner(
    private val apiFactory: LinqApiFactory,
    private val maxParallel: Int = MAX_PARALLEL,
    private val probeTimeoutMillis: Long = PROBE_TIMEOUT_MILLIS,
    private val range: Int = PORT_RANGE,
    private val defaultPort: Int = Constants.DEFAULT_PORT,
) {
    /**
     * The first port in `savedPort+1 .. savedPort+range`, then in the laptop's default range
     * (`defaultPort .. defaultPort+range`, where a restarted laptop goes back to), where a Linq server answers whose
     * id is [serverId] (or, when the id is unknown, any Linq server). The saved port itself is skipped. Null when
     * none does.
     */
    suspend fun scan(host: String, savedPort: Int, serverId: String?): Int? = coroutineScope {
        val semaphore = Semaphore(maxParallel)
        val ports = (((savedPort + 1)..(savedPort + range)) + (defaultPort..(defaultPort + range)))
            .filter { it in 1..MAX_PORT && it != savedPort }
            .distinct()
        val probes = ports.map { port -> port to async { semaphore.withPermit { matches(host, port, serverId) } } }
        val found = probes.firstOrNull { (_, probe) -> probe.await() }?.first
        probes.forEach { (_, probe) -> probe.cancel() }
        found
    }

    /**
     * Scans, then makes the found server prove it is the paired laptop ([LinqApi.verifyServer]) before the token
     * is used there. Returns the pairing with the new port (already saved through [persist]), or null.
     */
    suspend fun relocate(info: PairingInfo, deviceId: String, persist: suspend (PairingInfo) -> Unit): PairingInfo? {
        val port = scan(info.host, info.port, info.serverId) ?: return null
        val verified = apiFactory.create(ServerAddress(info.host, port), token = null).verifyServer(deviceId, info.token)
        if (verified != VerifyResult.Verified) return null
        val moved = info.copy(port = port)
        persist(moved)
        return moved
    }

    private suspend fun matches(host: String, port: Int, serverId: String?): Boolean {
        val health = withTimeoutOrNull(probeTimeoutMillis) { apiFactory.create(ServerAddress(host, port), token = null).health() }
        val body = (health as? AppResult.Success)?.value ?: return false
        return serverId == null || body.serverId == serverId
    }

    companion object {
        const val MAX_PARALLEL = 8
        const val PROBE_TIMEOUT_MILLIS = 400L
        const val PORT_RANGE = 20
        private const val MAX_PORT = 65_535
    }
}
