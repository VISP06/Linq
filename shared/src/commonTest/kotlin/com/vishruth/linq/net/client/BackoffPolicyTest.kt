package com.vishruth.linq.net.client

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackoffPolicyTest {

    @Test
    fun doublesFromOneSecondUpToThirtySeconds() {
        val policy = BackoffPolicy(jitterRatio = 0.0)
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (0..6).map(policy::delayMillis))
        assertEquals(30_000L, policy.delayMillis(1_000))
    }

    @Test
    fun jitterStaysWithinTwentyPercentAndUnderTheCap() {
        val policy = BackoffPolicy(random = Random(42))
        repeat(200) {
            val first = policy.delayMillis(0)
            assertTrue(first in 800L..1_200L, "first=$first")
            assertTrue(policy.delayMillis(10) in 24_000L..30_000L)
        }
    }
}
