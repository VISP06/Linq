package com.vishruth.linq.data

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.client.ApiError
import com.vishruth.linq.net.client.ServerAddress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakePairingRepository(initial: PairingInfo? = null) : PairingRepository {
    val state = MutableStateFlow<PairingState>(initial?.let { PairingState.Paired(it) } ?: PairingState.Unpaired)
    private val revoked = MutableStateFlow(false)
    var nextTest: AppResult<HealthResponse> = AppResult.Success(HealthResponse(version = "0.1.0", deviceName = "LAPTOP"))
    var nextPair: AppResult<String> = AppResult.Success("LAPTOP")

    /** When set, [pair] waits for it before answering, so tests can see the "pairing" state. */
    var pairGate: CompletableDeferred<Unit>? = null
    var remembered: Pair<String, String>? = null
    var revokeCalls = 0
    var unpairCalls = 0
    val pairedWith = mutableListOf<Pair<ServerAddress, String>>()

    override val pairingState: StateFlow<PairingState> = state.asStateFlow()
    override val revokedNotice: StateFlow<Boolean> = revoked.asStateFlow()

    override suspend fun lastInput(): Pair<String, String>? = remembered

    override suspend fun rememberInput(host: String, port: String) {
        remembered = host to port
    }

    override suspend fun testConnection(address: ServerAddress): AppResult<HealthResponse> = nextTest

    override suspend fun pair(address: ServerAddress, pin: String): AppResult<PairingInfo> {
        pairGate?.await()
        pairedWith += address to pin
        return when (val result = nextPair) {
            is AppResult.Failure -> result
            is AppResult.Success -> {
                val info = PairingInfo(address.host, address.port, "token", result.value)
                state.value = PairingState.Paired(info)
                AppResult.Success(info)
            }
        }
    }

    override suspend fun unpair() {
        unpairCalls++
        state.value = PairingState.Unpaired
    }

    override suspend fun onRevoked(token: String): Boolean {
        revokeCalls++
        val current = (state.value as? PairingState.Paired)?.info ?: return false
        if (current.token != token) return false
        state.value = PairingState.Unpaired
        revoked.value = true
        return true
    }

    val movedTo = mutableListOf<PairingInfo>()

    override suspend fun updateAddress(moved: PairingInfo): Boolean {
        val current = (state.value as? PairingState.Paired)?.info ?: return false
        if (current.token != moved.token) return false
        movedTo += moved
        state.value = PairingState.Paired(current.copy(host = moved.host, port = moved.port))
        return true
    }

    override fun consumeRevokedNotice() {
        revoked.value = false
    }

    fun failPairWith(error: ApiError) {
        nextPair = AppResult.Failure(error)
    }
}
