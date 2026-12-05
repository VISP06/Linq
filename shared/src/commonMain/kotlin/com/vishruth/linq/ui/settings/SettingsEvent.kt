package com.vishruth.linq.ui.settings

import com.vishruth.linq.net.PairedDeviceInfo

sealed interface SettingsEvent {
    data object StartPairing : SettingsEvent

    data object CancelPairing : SettingsEvent

    data object CopyPairingInfo : SettingsEvent

    data class RequestUnpair(val device: PairedDeviceInfo) : SettingsEvent

    data object ConfirmUnpair : SettingsEvent

    data object DismissUnpair : SettingsEvent

    data class MessageShown(val key: Long) : SettingsEvent

    data class DeviceNameChanged(val text: String) : SettingsEvent

    data object SaveDeviceName : SettingsEvent

    data object RequestUnpairPhone : SettingsEvent

    data object ConfirmUnpairPhone : SettingsEvent

    data object DismissUnpairPhone : SettingsEvent
}
