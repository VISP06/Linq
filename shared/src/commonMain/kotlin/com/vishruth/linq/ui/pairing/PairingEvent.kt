package com.vishruth.linq.ui.pairing

sealed interface PairingUiEvent {
    data class HostChanged(val text: String) : PairingUiEvent

    data class PortChanged(val text: String) : PairingUiEvent

    data class PinChanged(val text: String) : PairingUiEvent

    data object UseEmulatorAddress : PairingUiEvent

    data object TestConnection : PairingUiEvent

    data object Pair : PairingUiEvent

    data object DismissRevokedNotice : PairingUiEvent
}
