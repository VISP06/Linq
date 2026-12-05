package com.vishruth.linq.net

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** A pairing PIN that is currently valid. [pin] is a secret: show it, never log it. */
data class PairingSession(val pin: String, val expiresAtMillis: Long) {
    override fun toString(): String = "PairingSession(expiresAtMillis=$expiresAtMillis)"
}

data class PairedDeviceInfo(
    val deviceId: String,
    val deviceName: String,
    val pairedAt: Long,
    val lastSeenAt: Long,
    val online: Boolean = false,
)

sealed interface PairingEvent {
    data class Paired(val deviceName: String) : PairingEvent
}

/** What the Settings screen needs to pair phones. Only the desktop implements it. */
interface PairingController {
    val serverState: StateFlow<ServerState>

    /** The active PIN, or null when no pairing is in progress. */
    val session: StateFlow<PairingSession?>

    /** Local addresses (`<ip>`) a phone can reach this computer on. */
    val addresses: StateFlow<List<String>>

    val pairedDevices: Flow<List<PairedDeviceInfo>>

    /** Ids of paired phones that have the event connection open right now. */
    val onlineDeviceIds: StateFlow<Set<String>>

    val events: Flow<PairingEvent>

    fun startPairing()

    fun cancelPairing()

    /** Removes the phone, which revokes its token. */
    fun unpair(deviceId: String)
}
