package com.vishruth.linq.net.server

import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.PairedDeviceRepository
import com.vishruth.linq.model.PairedDevice
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** The phone behind a valid token. */
data class DevicePrincipal(val deviceId: String, val deviceName: String)

/** Checks bearer tokens against the stored hashes and keeps `lastSeenAt` current (at most once a minute per device). */
class TokenAuthenticator(
    private val devices: PairedDeviceRepository,
    private val clock: Clock,
) {
    private val lastTouch = ConcurrentHashMap<String, Long>()

    suspend fun authenticate(token: String): DevicePrincipal? {
        if (token.isEmpty() || token.length > MAX_TOKEN_LENGTH) return null
        val presented = TokenHasher.sha256Hex(token).encodeToByteArray()
        var match: PairedDevice? = null
        for (device in devices.getAll()) {
            if (MessageDigest.isEqual(presented, device.tokenHash.encodeToByteArray())) match = device
        }
        return match?.also { touch(it.deviceId) }?.let { DevicePrincipal(it.deviceId, it.deviceName) }
    }

    private suspend fun touch(deviceId: String) {
        val now = clock.nowMillis()
        val previous = lastTouch[deviceId]
        if (previous != null && now - previous < TOUCH_INTERVAL_MILLIS) return
        lastTouch[deviceId] = now
        devices.touch(deviceId, now)
    }

    private companion object {
        const val MAX_TOKEN_LENGTH = 512
        const val TOUCH_INTERVAL_MILLIS = 60_000L
    }
}
