package com.vishruth.linq.ui.settings

import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.net.PairedDeviceInfo
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.platform.AdvertiserState
import com.vishruth.linq.update.UpdateStatus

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

    data class NameSaved(override val key: Long) : SettingsMessage

    data class Cleared(override val key: Long) : SettingsMessage

    data class AutostartFailed(override val key: Long) : SettingsMessage

    data class OpenFailed(override val key: Long) : SettingsMessage
}

enum class DeviceNameError { BLANK, TOO_LONG }

/** The phone's own section: which laptop it is paired with, and its device name. */
data class PhoneSettingsState(
    val laptopName: String? = null,
    val laptopAddress: String? = null,
    val connection: ConnectionState = ConnectionState.OFFLINE,
    val deviceName: String = "",
    val savedDeviceName: String = "",
    val deviceNameError: DeviceNameError? = null,
    val confirmUnpair: Boolean = false,
    val startOnBoot: Boolean = true,
    val notificationsEnabled: Boolean = true,
    /** Why the phone is not connected (shown while not connected). */
    val lastError: ConnectionError? = null,
) {
    val canSaveName: Boolean get() = deviceNameError == null && deviceName.trim() != savedDeviceName
}

/** Desktop only: the clipboard switches and whether capture is paused from the tray. */
data class ClipboardSettingsState(
    val captureEnabled: Boolean = true,
    val autoCopyEnabled: Boolean = true,
    val paused: Boolean = false,
)

/** Desktop only: the "Let my phone find this laptop" switch and what the announcement is doing. */
data class DiscoverySettingsState(
    val enabled: Boolean = true,
    val status: AdvertiserState = AdvertiserState.Off,
)

/** Both platforms: the two Appearance switches. */
data class AppearanceSettingsState(
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
)

/** Both platforms: storage used on this device and the "Clear all items" confirmation. */
data class StorageSettingsState(
    val usedBytes: Long? = null,
    val confirmClear: Boolean = false,
    val clearing: Boolean = false,
)

/** Desktop only: "Start with Windows". [unavailableReason] disables the switch and says why. */
data class AutostartSettingsState(
    val enabled: Boolean = false,
    val unavailableReason: String? = null,
    val busy: Boolean = false,
)

/**
 * Both platforms: the app name and version, the update check and its result. [showDebugApkNote] is true on Android,
 * where a debug build must be uninstalled before the release APK can be installed.
 */
data class AboutSettingsState(
    val version: String,
    val status: UpdateStatus = UpdateStatus.Idle,
    val autoCheck: Boolean = false,
    val showDebugApkNote: Boolean = false,
)

/**
 * [pairingAvailable] is true on the laptop (it pairs phones). [phone] is set on the phone (it pairs with a laptop).
 */
data class SettingsUiState(
    val pairingAvailable: Boolean = false,
    val server: ServerState = ServerState.Stopped,
    val pairing: PairingUiState = PairingUiState(),
    val devices: List<PairedDeviceInfo> = emptyList(),
    val confirmUnpair: PairedDeviceInfo? = null,
    val message: SettingsMessage? = null,
    val phone: PhoneSettingsState? = null,
    val clipboard: ClipboardSettingsState? = null,
    val discovery: DiscoverySettingsState? = null,
    val storage: StorageSettingsState? = null,
    val autostart: AutostartSettingsState? = null,
    val about: AboutSettingsState? = null,
    val appearance: AppearanceSettingsState? = null,
)
