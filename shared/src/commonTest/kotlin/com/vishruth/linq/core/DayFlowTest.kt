package com.vishruth.linq.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class DayFlowTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val midnightUtcMar11 = 1_710_115_200_000L

    @Test
    fun emitsTheNextDayJustAfterMidnight() = runTest {
        val start = midnightUtcMar11 - hour
        val clock = Clock { start + testScheduler.currentTime }
        val days = mutableListOf<DayRange>()
        backgroundScope.launch { currentDay(clock, { "UTC" }, maxCheckMillis = Long.MAX_VALUE).toList(days) }
        runCurrent()
        assertEquals(listOf(DayRange(midnightUtcMar11 - day, midnightUtcMar11)), days)

        advanceTimeBy(hour)
        runCurrent()
        assertEquals(1, days.size)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(DayRange(midnightUtcMar11, midnightUtcMar11 + day), days.last())
        assertEquals(2, days.size)
    }

    @Test
    fun rollsOverCorrectlyOnADaylightSavingDay() = runTest {
        // 2024-03-10 in Los Angeles is 23 hours long; the next day starts at 00:00 PDT.
        val startMar10 = 1_710_057_600_000L
        val startMar11 = startMar10 + 23 * hour
        val clock = Clock { startMar10 + hour + testScheduler.currentTime }
        val days = mutableListOf<DayRange>()
        backgroundScope.launch { currentDay(clock, { "America/Los_Angeles" }, maxCheckMillis = Long.MAX_VALUE).toList(days) }
        runCurrent()
        assertEquals(listOf(DayRange(startMar10, startMar11)), days)

        advanceTimeBy(22 * hour + 2)
        runCurrent()
        assertEquals(listOf(DayRange(startMar10, startMar11), DayRange(startMar11, startMar11 + day)), days)
    }

    @Test
    fun aClockJumpShowsWithinTheCheckInterval() = runTest {
        val debugClock = DebugClock(Clock { midnightUtcMar11 + hour + testScheduler.currentTime })
        val days = mutableListOf<DayRange>()
        backgroundScope.launch { currentDay(debugClock, { "UTC" }, maxCheckMillis = 10_000).toList(days) }
        runCurrent()
        assertEquals(1, days.size)

        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(1, days.size)

        debugClock.shiftDays(1)
        advanceTimeBy(10_001)
        runCurrent()
        assertEquals(DayRange(midnightUtcMar11 + day, midnightUtcMar11 + 2 * day), days.last())
        assertEquals(2, days.size)
    }

    @Test
    fun debugClockAddsWholeDays() {
        val clock = DebugClock(Clock { 1_000L })
        assertEquals(1_000L, clock.nowMillis())
        clock.shiftDays(1)
        clock.shiftDays(2)
        assertEquals(1_000L + 3 * day, clock.nowMillis())
        assertEquals(3 * day, clock.offsetMillis.value)
    }
}
