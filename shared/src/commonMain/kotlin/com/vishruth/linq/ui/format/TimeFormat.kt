package com.vishruth.linq.ui.format

import com.vishruth.linq.ui.Strings

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val HOURS_PER_DAY = 24L

/** Short relative time such as "just now", "5 min ago", "2 h ago" or "3 d ago". Future times read as "just now". */
fun formatRelativeTime(createdAtMillis: Long, nowMillis: Long): String {
    val minutes = (nowMillis - createdAtMillis) / MILLIS_PER_MINUTE
    return when {
        minutes < 1 -> Strings.JUST_NOW
        minutes < MINUTES_PER_HOUR -> Strings.minutesAgo(minutes)
        minutes < MINUTES_PER_HOUR * HOURS_PER_DAY -> Strings.hoursAgo(minutes / MINUTES_PER_HOUR)
        else -> Strings.daysAgo(minutes / (MINUTES_PER_HOUR * HOURS_PER_DAY))
    }
}
