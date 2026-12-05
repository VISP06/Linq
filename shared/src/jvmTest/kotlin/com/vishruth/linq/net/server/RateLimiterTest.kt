package com.vishruth.linq.net.server

import com.vishruth.linq.core.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RateLimiterTest {
    private var now = 0L
    private val limiter = RateLimiter(Clock { now }, maxRequests = 3, windowMillis = 60_000)

    @Test
    fun allowsUpToTheLimitThenReportsSecondsUntilTheWindowEnds() {
        repeat(3) { assertNull(limiter.tryAcquire("a")) }
        now = 10_500
        assertEquals(50, limiter.tryAcquire("a"))
    }

    @Test
    fun keysAreIndependentAndTheWindowResets() {
        repeat(3) { limiter.tryAcquire("a") }
        assertNull(limiter.tryAcquire("b"))
        now = 60_000
        assertNull(limiter.tryAcquire("a"))
    }
}
