package com.vishruth.linq.data

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.client.ServerAddress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface PairingState {
    data object Unpaired : PairingState

    data class Paired(val info: PairingInfo) : PairingState
}

/** The phone's side of pairing with a laptop. */
interface PairingRepository {
    val pairingState: Flow<PairingState>

    /** True after the laptop revoked this phone, until [consumeRevokedNotice] is called. */
    val revokedNotice: StateFlow<Boolean>

    /** Last address and port typed on the pairing screen, or null. */
    suspend fun lastInput(): Pair<String, String>?

    suspend fun rememberInput(host: String, port: String)

    /** Calls `/health`. Failures carry a `net.client.ApiError`. */
    suspend fun testConnection(address: ServerAddress): AppResult<HealthResponse>

    /** Pairs with the laptop and, on success only, saves the pairing. */
    suspend fun pair(address: ServerAddress, pin: String): AppResult<PairingInfo>

    /** Tells the laptop (best effort, failures ignored) and always clears the local pairing. */
    suspend fun unpair()

    /**
     * The laptop answered 401 for [token]: clear the pairing if it still uses that token and raise the
     * revoked notice. Returns true if the pairing was cleared by this call.
     */
    suspend fun onRevoked(token: String): Boolean

    fun consumeRevokedNotice()

    /**
     * The laptop was found (and verified) at a new address: saves [moved] if the pairing still uses its token.
     * Returns true when it was saved.
     */
    suspend fun updateAddress(moved: PairingInfo): Boolean
}
