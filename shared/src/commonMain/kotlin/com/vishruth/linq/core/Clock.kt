package com.vishruth.linq.core

import kotlin.time.Clock as KotlinClock

/** Source of the current time. All time-dependent logic must use this so it can be faked in tests. */
fun interface Clock {
    /** Current time in epoch milliseconds (UTC). */
    fun nowMillis(): Long
}

object SystemClock : Clock {
    override fun nowMillis(): Long = KotlinClock.System.now().toEpochMilliseconds()
}
