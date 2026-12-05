package com.vishruth.linq.platform.discovery

import com.vishruth.linq.app.AppService
import com.vishruth.linq.net.server.LocalAddresses
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The laptop's usable private IPv4 addresses ([LocalAddresses], which skips VPN, VM and Docker adapters), read
 * again every [pollMillis] (plain `NetworkInterface` polling, no native hooks). [addresses] only emits changes.
 */
class AddressMonitor(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val find: () -> List<String> = LocalAddresses::find,
    private val pollMillis: Long = POLL_MILLIS,
) : AppService {
    private val mutableAddresses = MutableStateFlow<List<String>>(emptyList())
    val addresses: StateFlow<List<String>> = mutableAddresses.asStateFlow()
    private var job: Job? = null

    override suspend fun start() {
        if (job != null) return
        refresh()
        job = scope.launch {
            while (true) {
                delay(pollMillis)
                refresh()
            }
        }
    }

    /** Reads the addresses now (for example after a resume from sleep). */
    suspend fun refresh() {
        mutableAddresses.value = withContext(dispatcher) { find() }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        const val POLL_MILLIS = 5_000L
    }
}
