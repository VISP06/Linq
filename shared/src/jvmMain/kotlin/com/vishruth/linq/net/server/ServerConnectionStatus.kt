package com.vishruth.linq.net.server

import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.net.ConnectionStatus
import com.vishruth.linq.net.ServerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Desktop [ConnectionStatus]. The laptop is the server, so the chip shows whether a phone is online:
 * server running with a connected phone = Connected, running without one (or starting) = Searching
 * (shown as "Waiting for phone"), stopped or failed = Offline.
 */
class ServerConnectionStatus(
    serverState: StateFlow<ServerState>,
    connectedPhones: StateFlow<Set<String>>,
    scope: CoroutineScope,
) : ConnectionStatus {
    override val state: StateFlow<ConnectionState> = combine(serverState, connectedPhones, ::toConnectionState)
        .stateIn(scope, SharingStarted.Eagerly, toConnectionState(serverState.value, connectedPhones.value))

    override fun setForeground(inForeground: Boolean) = Unit

    /** Desktop changes reach phones through the event WebSocket by themselves. */
    override fun kick() = Unit

    private fun toConnectionState(server: ServerState, phones: Set<String>): ConnectionState = when (server) {
        is ServerState.Running -> if (phones.isEmpty()) ConnectionState.SEARCHING else ConnectionState.CONNECTED
        ServerState.Starting -> ConnectionState.SEARCHING
        ServerState.Stopped, is ServerState.Failed -> ConnectionState.OFFLINE
    }
}
