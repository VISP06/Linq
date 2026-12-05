package com.vishruth.linq.ui.pairing

import com.vishruth.linq.net.discovery.DiscoveredServer

sealed interface PairingUiEvent {
    data class HostChanged(val text: String) : PairingUiEvent

    data class PortChanged(val text: String) : PairingUiEvent

    data class PinChanged(val text: String) : PairingUiEvent

    data object UseEmulatorAddress : PairingUiEvent

    data object TestConnection : PairingUiEvent

    data object Pair : PairingUiEvent

    data object DismissRevokedNotice : PairingUiEvent

    /** The screen became visible (discovery runs) or hidden (it stops, saving battery). */
    data class ScreenVisible(val visible: Boolean) : PairingUiEvent

    /** Fills in host and port from a laptop found on the network. It does not pair. */
    data class UseDiscovered(val server: DiscoveredServer) : PairingUiEvent
}
