package com.vishruth.linq.net.client

import kotlin.random.Random

/**
 * Exponential reconnect delays: [initialMillis], twice that, four times ... capped at [maxMillis], each moved
 * by up to +-[jitterRatio] so many phones do not retry in lockstep.
 */
class BackoffPolicy(
    private val initialMillis: Long = 1_000L,
    private val maxMillis: Long = 30_000L,
    private val jitterRatio: Double = 0.2,
    private val random: Random = Random.Default,
) {
    init {
        require(initialMillis > 0 && maxMillis >= initialMillis) { "invalid backoff bounds" }
        require(jitterRatio in 0.0..1.0) { "jitterRatio must be in 0..1" }
    }

    /** Delay before retry number [attempt] (0 = first retry). */
    fun delayMillis(attempt: Int): Long {
        val shift = attempt.coerceIn(0, MAX_SHIFT)
        val base = (initialMillis shl shift).coerceAtMost(maxMillis)
        val jitter = base * jitterRatio
        val jittered = base - jitter + random.nextDouble() * 2 * jitter
        return jittered.toLong().coerceIn(0, maxMillis)
    }

    private companion object {
        const val MAX_SHIFT = 20
    }
}
