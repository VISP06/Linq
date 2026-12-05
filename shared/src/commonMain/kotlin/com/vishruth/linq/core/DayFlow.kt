package com.vishruth.linq.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * The local day that contains [Clock.nowMillis], emitted again whenever it changes: it waits until just after the
 * next local midnight, but never longer than [maxCheckMillis], so a changed time zone or a shifted debug clock is
 * also picked up. Only changes are emitted.
 */
fun currentDay(clock: Clock, zoneId: () -> String, maxCheckMillis: Long = DAY_CHECK_MILLIS): Flow<DayRange> = flow {
    while (true) {
        val now = clock.nowMillis()
        val day = dayRangeContaining(now, zoneId())
        emit(day)
        delay((day.endMillis - now + 1).coerceIn(1, maxCheckMillis))
    }
}.distinctUntilChanged()

/** How often the current day is re-checked at most (also the delay for a debug clock shift to show). */
const val DAY_CHECK_MILLIS = 10_000L

/** A calendar date in some time zone. [month] is 1 to 12. */
data class LocalDateParts(val year: Int, val month: Int, val day: Int)
