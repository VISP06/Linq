package com.vishruth.linq.net.server

import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.net.ConnectionStatus
import com.vishruth.linq.net.ServerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Desktop [ConnectionStatus]. The laptop is the server, so the chip shows whether the server is up:
 * Running = Connected, Starting = Searching, Stopped or Failed = Offline.
 */
class ServerConnectionStatus(serverState: StateFlow<ServerState>, scope: CoroutineScope) : ConnectionStatus {
    override val state: StateFlow<ConnectionState> = serverState
        .map { it.toConnectionState() }
        .stateIn(scope, SharingStarted.Eagerly, serverState.value.toConnectionState())

    override fun setForeground(inForeground: Boolean) = Unit

    private fun ServerState.toConnectionState(): ConnectionState = when (this) {
        is ServerState.Running -> ConnectionState.CONNECTED
        ServerState.Starting -> ConnectionState.SEARCHING
        ServerState.Stopped, is ServerState.Failed -> ConnectionState.OFFLINE
    }
}
