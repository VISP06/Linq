package com.vishruth.linq.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClockTest {

    @Test
    fun fakeClockReturnsFixedTime() {
        val clock = Clock { 1_000L }
        assertEquals(1_000L, clock.nowMillis())
    }

    @Test
    fun systemClockIsAfter2020() {
        assertTrue(SystemClock.nowMillis() > 1_577_836_800_000L)
    }
}
