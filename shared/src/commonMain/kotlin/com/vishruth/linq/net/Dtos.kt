package com.vishruth.linq.net

import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(val app: String = APP_ID, val version: String, val deviceName: String) {
    companion object {
        const val APP_ID = "linq"
    }
}

/** Never log this: [pin] is a secret. */
@Serializable
data class PairRequest(val pin: String, val deviceId: String, val deviceName: String) {
    override fun toString(): String = "PairRequest(deviceId=$deviceId, deviceName=$deviceName)"
}

/** Never log this: [token] is a secret. It is only ever sent once. */
@Serializable
data class PairResponse(val token: String, val serverDeviceName: String) {
    override fun toString(): String = "PairResponse(serverDeviceName=$serverDeviceName)"
}

@Serializable
data class ErrorResponse(val error: String, val retryAfterSeconds: Int? = null)

/** [deviceId] is the id of the authenticated phone. */
@Serializable
data class MeResponse(val serverDeviceName: String, val deviceId: String)
