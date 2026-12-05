package com.vishruth.linq.net.client

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.net.ConnectionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Phone-side [ConnectionStatus]: while the app is in the foreground and paired, calls `GET /me` right away and
 * then every [connectedIntervalMillis] ([offlineIntervalMillis] while the laptop is unreachable).
 * A 401 means the laptop revoked this phone, so the pairing is cleared.
 * Each foreground start and each new pairing restarts the loop, so the first check happens immediately.
 */
class ConnectionMonitor(
    private val pairing: PairingRepository,
    private val apiFactory: LinqApiFactory,
    private val scope: CoroutineScope,
    private val connectedIntervalMillis: Long = CONNECTED_INTERVAL_MILLIS,
    private val offlineIntervalMillis: Long = OFFLINE_INTERVAL_MILLIS,
) : ConnectionStatus, AppService {
    private val mutableState = MutableStateFlow(ConnectionState.OFFLINE)
    private val foreground = MutableStateFlow(false)
    private var job: Job? = null

    override val state: StateFlow<ConnectionState> = mutableState.asStateFlow()

    override fun setForeground(inForeground: Boolean) {
        foreground.value = inForeground
    }

    override suspend fun start() {
        if (job != null) return
        job = scope.launch {
            combine(foreground, pairing.pairingState) { inForeground, state ->
                (state as? PairingState.Paired)?.takeIf { inForeground }
            }.distinctUntilChanged().collectLatest { paired ->
                if (paired == null) {
                    mutableState.value = ConnectionState.OFFLINE
                } else {
                    monitor(paired)
                }
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun monitor(paired: PairingState.Paired) {
        val info = paired.info
        val api = apiFactory.create(ServerAddress(info.host, info.port), info.token)
        if (mutableState.value != ConnectionState.CONNECTED) mutableState.value = ConnectionState.SEARCHING
        while (true) {
            val wait = when (val result = api.me()) {
                is AppResult.Success -> {
                    mutableState.value = ConnectionState.CONNECTED
                    connectedIntervalMillis
                }
                is AppResult.Failure -> {
                    if (result.apiErrorOrNull() == ApiError.Unauthorized) {
                        mutableState.value = ConnectionState.OFFLINE
                        pairing.onRevoked(info.token)
                        return
                    }
                    mutableState.value = ConnectionState.OFFLINE
                    offlineIntervalMillis
                }
            }
            delay(wait)
        }
    }

    companion object {
        const val CONNECTED_INTERVAL_MILLIS = 15_000L
        const val OFFLINE_INTERVAL_MILLIS = 5_000L
    }
}
