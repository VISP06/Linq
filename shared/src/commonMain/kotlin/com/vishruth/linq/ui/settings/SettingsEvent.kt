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

    data class StartOnBootChanged(val enabled: Boolean) : SettingsEvent

    data object OpenBatterySettings : SettingsEvent

    data object OpenNotificationSettings : SettingsEvent

    /** The screen became visible again: re-read state that can change outside the app (notification permission). */
    data object Refresh : SettingsEvent

    data class CaptureClipboardChanged(val enabled: Boolean) : SettingsEvent

    /** Desktop: "Let my phone find this laptop automatically". */
    data class DiscoverableChanged(val enabled: Boolean) : SettingsEvent

    /** Phone: look for the laptop now (port scan and discovery). */
    data object FindLaptopAgain : SettingsEvent

    data object RequestClearAll : SettingsEvent

    data object ConfirmClearAll : SettingsEvent

    data object DismissClearAll : SettingsEvent

    /** Desktop: "Start with Windows". */
    data class StartWithWindowsChanged(val enabled: Boolean) : SettingsEvent

    data class AutoCopyChanged(val enabled: Boolean) : SettingsEvent

    data object ResumeCapture : SettingsEvent

    data object RequestUnpairPhone : SettingsEvent

    data object ConfirmUnpairPhone : SettingsEvent

    data object DismissUnpairPhone : SettingsEvent

    /** "Check for updates" (the only time the app contacts GitHub, unless automatic checks are on). */
    data object CheckForUpdates : SettingsEvent

    /** "Get latest release": opens the installer or the release page in the browser. */
    data object OpenLatestRelease : SettingsEvent

    data class AutoCheckUpdatesChanged(val enabled: Boolean) : SettingsEvent

    /** Appearance: "Reduce transparency". */
    data class ReduceTransparencyChanged(val enabled: Boolean) : SettingsEvent

    /** Appearance: "Reduce motion". */
    data class ReduceMotionChanged(val enabled: Boolean) : SettingsEvent
}
