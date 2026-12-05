package com.vishruth.linq.ui.settings

import com.vishruth.linq.net.PairedDeviceInfo
import com.vishruth.linq.net.ServerState

/** [pin] and [secondsLeft] are set while a pairing PIN is shown. */
data class PairingUiState(
    val pin: String? = null,
    val secondsLeft: Int = 0,
    val addresses: List<String> = emptyList(),
    val port: Int? = null,
)

sealed interface SettingsMessage {
    val key: Long

    data class Paired(override val key: Long, val deviceName: String) : SettingsMessage

    data class Copied(override val key: Long) : SettingsMessage

    data class PinExpired(override val key: Long) : SettingsMessage
}

/** [pairingAvailable] is false on Android: the phone side does not pair other devices. */
data class SettingsUiState(
    val pairingAvailable: Boolean = false,
    val server: ServerState = ServerState.Stopped,
    val pairing: PairingUiState = PairingUiState(),
    val devices: List<PairedDeviceInfo> = emptyList(),
    val confirmUnpair: PairedDeviceInfo? = null,
    val message: SettingsMessage? = null,
)
