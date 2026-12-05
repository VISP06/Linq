package com.vishruth.linq.data

/** Where and how this device is paired. [token] is a secret and must never be logged. */
data class PairingInfo(
    val host: String,
    val port: Int,
    val token: String,
    val peerName: String,
) {
    override fun toString(): String = "PairingInfo(host=$host, port=$port, peerName=$peerName)"
}
