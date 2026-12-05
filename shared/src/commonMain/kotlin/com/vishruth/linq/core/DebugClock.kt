package com.vishruth.linq.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Debug builds only: [base] plus an offset that the "Shift clock +1 day" action moves forward, so History,
 * midnight rollover and the 7-day cleanup can be checked by hand. The offset lives in memory (a restart resets it).
 */
class DebugClock(private val base: Clock) : Clock {
    private val mutableOffset = MutableStateFlow(0L)
    val offsetMillis: StateFlow<Long> = mutableOffset.asStateFlow()

    override fun nowMillis(): Long = base.nowMillis() + mutableOffset.value

    fun shiftDays(days: Int) {
        mutableOffset.value += days * MILLIS_PER_DAY
    }

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}
