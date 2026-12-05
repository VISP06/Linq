package com.vishruth.linq.net.client

import kotlin.time.TimeSource

/** Milliseconds from a monotonic clock (not affected by wall-clock changes), starting at 0 when created. */
fun monotonicClock(): () -> Long {
    val start = TimeSource.Monotonic.markNow()
    return { start.elapsedNow().inWholeMilliseconds }
}
