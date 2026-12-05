package com.vishruth.linq.net.server

import com.vishruth.linq.core.Clock

/** Fixed-window request counter per key (for example a client IP). */
class RateLimiter(
    private val clock: Clock,
    private val maxRequests: Int,
    private val windowMillis: Long,
) {
    private class Window(val startMillis: Long, var count: Int)

    private val windows = HashMap<String, Window>()

    /** Counts one request. Returns null if it is allowed, otherwise the seconds until the window ends. */
    @Synchronized
    fun tryAcquire(key: String): Int? {
        val now = clock.nowMillis()
        if (windows.size > MAX_TRACKED_KEYS) windows.entries.removeAll { now - it.value.startMillis >= windowMillis }
        val current = windows[key]?.takeIf { now - it.startMillis < windowMillis } ?: Window(now, 0).also { windows[key] = it }
        if (current.count >= maxRequests) {
            return ((current.startMillis + windowMillis - now + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()
        }
        current.count++
        return null
    }

    private companion object {
        const val MAX_TRACKED_KEYS = 1000
        const val MILLIS_PER_SECOND = 1000L
    }
}
