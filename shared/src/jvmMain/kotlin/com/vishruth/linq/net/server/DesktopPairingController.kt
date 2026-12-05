package com.vishruth.linq.net.server

import com.vishruth.linq.core.AppDispatchers
import com.vishruth.linq.data.PairedDeviceRepository
import com.vishruth.linq.net.PairedDeviceInfo
import com.vishruth.linq.net.PairingController
import com.vishruth.linq.net.PairingEvent
import com.vishruth.linq.net.PairingSession
import com.vishruth.linq.net.ServerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Desktop implementation of [PairingController] on top of the server, the pairing manager and the device list. */
class DesktopPairingController(
    private val server: ServerController,
    private val pairing: PairingManager,
    private val devices: PairedDeviceRepository,
    private val connectedPhones: ConnectedPhones,
    private val scope: CoroutineScope,
    private val dispatchers: AppDispatchers,
    liveAddresses: Flow<List<String>>? = null,
    private val findAddresses: () -> List<String> = LocalAddresses::find,
) : PairingController {
    private val mutableAddresses = MutableStateFlow<List<String>>(emptyList())

    init {
        // The address list on the pairing card follows network changes while it is shown.
        liveAddresses?.let { flow -> scope.launch { flow.collect { mutableAddresses.value = it } } }
    }

    override val serverState: StateFlow<ServerState> get() = server.state
    override val session: StateFlow<PairingSession?> get() = pairing.session
    override val addresses: StateFlow<List<String>> = mutableAddresses.asStateFlow()
    override val pairedDevices: Flow<List<PairedDeviceInfo>> =
        devices.observeAll().map { list -> list.map { PairedDeviceInfo(it.deviceId, it.deviceName, it.pairedAt, it.lastSeenAt) } }
    override val events: Flow<PairingEvent> get() = pairing.events
    override val onlineDeviceIds: StateFlow<Set<String>> get() = connectedPhones.ids

    override fun startPairing() {
        pairing.startPairing()
        scope.launch { mutableAddresses.value = withContext(dispatchers.io) { findAddresses() } }
    }

    override fun cancelPairing() {
        pairing.cancel()
    }

    override fun unpair(deviceId: String) {
        scope.launch {
            devices.remove(deviceId)
            connectedPhones.revoke(deviceId)
        }
    }
}
