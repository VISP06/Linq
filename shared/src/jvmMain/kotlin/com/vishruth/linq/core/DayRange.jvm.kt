package com.vishruth.linq.core

import java.util.Calendar
import java.util.TimeZone

actual fun systemZoneId(): String = TimeZone.getDefault().id

actual fun startOfDayMillis(epochMillis: Long, zoneId: String, dayOffset: Int): Long {
    val calendar = Calendar.getInstance(TimeZone.getTimeZone(zoneId))
    calendar.timeInMillis = epochMillis
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    calendar.add(Calendar.DAY_OF_YEAR, dayOffset)
    return calendar.timeInMillis
}

actual fun localDateOf(epochMillis: Long, zoneId: String): LocalDateParts {
    val calendar = Calendar.getInstance(TimeZone.getTimeZone(zoneId))
    calendar.timeInMillis = epochMillis
    return LocalDateParts(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH))
}
