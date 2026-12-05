package com.vishruth.linq.data

/**
 * Where and how this device is paired. [token] is a secret and must never be logged. [serverId] is the laptop's
 * stable id from `/health` at pairing time; null for pairings made before M10 (then discovery cannot match by id
 * and the saved host is used).
 */
data class PairingInfo(
    val host: String,
    val port: Int,
    val token: String,
    val peerName: String,
    val serverId: String? = null,
) {
    override fun toString(): String = "PairingInfo(host=$host, port=$port, peerName=$peerName, serverId=$serverId)"
}
