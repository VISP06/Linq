package com.vishruth.linq.data

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.client.LinqApiFactory
import com.vishruth.linq.net.client.ServerAddress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DefaultPairingRepository(
    private val settings: SettingsStore,
    private val apiFactory: LinqApiFactory,
    private val logger: Logger,
) : PairingRepository {
    private val mutex = Mutex()
    private val mutableRevoked = MutableStateFlow(false)

    override val pairingState: Flow<PairingState> = settings.pairing.map { info ->
        if (info == null) PairingState.Unpaired else PairingState.Paired(info)
    }

    override val revokedNotice: StateFlow<Boolean> = mutableRevoked.asStateFlow()

    override suspend fun lastInput(): Pair<String, String>? = settings.lastServerInput.first()

    override suspend fun rememberInput(host: String, port: String) = settings.setLastServerInput(host, port)

    override suspend fun testConnection(address: ServerAddress): AppResult<HealthResponse> =
        apiFactory.create(address, token = null).health()

    override suspend fun pair(address: ServerAddress, pin: String): AppResult<PairingInfo> {
        val deviceId = settings.ensureDeviceId()
        val deviceName = settings.deviceName.first()
        val api = apiFactory.create(address, token = null)
        return when (val result = api.pair(pin, deviceId, deviceName)) {
            is AppResult.Failure -> result
            is AppResult.Success -> {
                // Best effort: an older laptop has no server id, and then discovery falls back to the saved host.
                val serverId = (api.health() as? AppResult.Success)?.value?.serverId
                val info = PairingInfo(address.host, address.port, result.value.token, result.value.serverDeviceName, serverId)
                mutex.withLock { settings.setPairing(info) }
                mutableRevoked.value = false
                logger.info(TAG, "Paired with laptop at ${address.host}:${address.port}")
                AppResult.Success(info)
            }
        }
    }

    override suspend fun unpair() {
        val info = settings.pairing.first() ?: return
        apiFactory.create(ServerAddress(info.host, info.port), info.token).unpair()
        mutex.withLock { settings.clearPairing() }
        logger.info(TAG, "Unpaired from the phone")
    }

    override suspend fun onRevoked(token: String): Boolean = mutex.withLock {
        val current = settings.pairing.first()
        if (current == null || current.token != token) return false
        // Set the notice first, so anyone who sees the pairing disappear also sees why.
        mutableRevoked.value = true
        settings.clearPairing()
        logger.info(TAG, "The laptop revoked this phone")
        true
    }

    override suspend fun updateAddress(moved: PairingInfo): Boolean = mutex.withLock {
        val current = settings.pairing.first()
        if (current == null || current.token != moved.token) return false
        settings.setPairing(current.copy(host = moved.host, port = moved.port))
        logger.info(TAG, "Laptop found at ${moved.host}:${moved.port}")
        true
    }

    override fun consumeRevokedNotice() {
        mutableRevoked.value = false
    }

    private companion object {
        const val TAG = "Pairing"
    }
}
