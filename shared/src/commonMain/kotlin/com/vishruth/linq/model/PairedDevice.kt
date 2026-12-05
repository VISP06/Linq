package com.vishruth.linq.model

/** A phone that has paired with this desktop. [tokenHash] is the SHA-256 (hex) of its token, never the token. */
data class PairedDevice(
    val deviceId: String,
    val deviceName: String,
    val tokenHash: String,
    val pairedAt: Long,
    val lastSeenAt: Long,
) {
    override fun toString(): String = "PairedDevice(deviceId=$deviceId, deviceName=$deviceName)"
}
