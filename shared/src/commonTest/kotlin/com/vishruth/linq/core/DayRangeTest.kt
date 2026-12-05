package com.vishruth.linq.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DayRangeTest {
    private val midnightUtcMar11 = 1_710_115_200_000L
    private val hour = 3_600_000L

    @Test
    fun utcDayRangeIsMidnightToMidnight() {
        val range = dayRangeContaining(midnightUtcMar11 - 1, "UTC")
        assertEquals(midnightUtcMar11 - 24 * hour, range.startMillis)
        assertEquals(midnightUtcMar11, range.endMillis)
        assertFalse(midnightUtcMar11 in range)
        assertTrue(midnightUtcMar11 - 1 in range)
    }

    @Test
    fun offsetZoneShiftsMidnight() {
        val range = dayRangeContaining(midnightUtcMar11, "Asia/Kolkata")
        assertEquals(midnightUtcMar11 - 5 * hour - 30 * 60_000, range.startMillis)
        assertEquals(range.startMillis + 24 * hour, range.endMillis)
    }

    @Test
    fun dayWithDaylightSavingStartIsTwentyThreeHours() {
        val range = dayRangeContaining(midnightUtcMar11 - 12 * hour, "America/Los_Angeles")
        assertEquals(midnightUtcMar11 - 16 * hour, range.startMillis)
        assertEquals(midnightUtcMar11 + 7 * hour, range.endMillis)
        assertEquals(23 * hour, range.endMillis - range.startMillis)
    }

    @Test
    fun dayOffsetMovesByCalendarDays() {
        val start = startOfDayMillis(midnightUtcMar11 + hour, "UTC")
        assertEquals(midnightUtcMar11, start)
        assertEquals(midnightUtcMar11 - 24 * hour, startOfDayMillis(midnightUtcMar11 + hour, "UTC", dayOffset = -1))
    }
}
