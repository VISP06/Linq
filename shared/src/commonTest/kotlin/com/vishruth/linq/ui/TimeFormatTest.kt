package com.vishruth.linq.ui

import com.vishruth.linq.ui.format.formatRelativeTime
import kotlin.test.Test
import kotlin.test.assertEquals

class TimeFormatTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val now = 10_000_000_000L

    private fun at(offset: Long) = formatRelativeTime(now - offset, now)

    @Test
    fun underAMinuteIsJustNow() {
        assertEquals("just now", at(0))
        assertEquals("just now", at(59_999))
    }

    @Test
    fun futureTimesAreJustNow() {
        assertEquals("just now", at(-5 * minute))
    }

    @Test
    fun minutesAreFlooredAndLabelled() {
        assertEquals("1 min ago", at(minute))
        assertEquals("5 min ago", at(5 * minute + 30_000))
        assertEquals("59 min ago", at(59 * minute + 59_000))
    }

    @Test
    fun hoursAreFlooredAndLabelled() {
        assertEquals("1 h ago", at(hour))
        assertEquals("2 h ago", at(2 * hour + 59 * minute))
        assertEquals("23 h ago", at(23 * hour + 59 * minute))
    }

    @Test
    fun daysAfter24Hours() {
        assertEquals("1 d ago", at(24 * hour))
        assertEquals("3 d ago", at(3 * 24 * hour + hour))
    }
}
