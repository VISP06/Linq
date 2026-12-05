package com.vishruth.linq.core

/** A half-open time range `[startMillis, endMillis)` in epoch milliseconds. */
data class DayRange(val startMillis: Long, val endMillis: Long) {
    operator fun contains(millis: Long): Boolean = millis >= startMillis && millis < endMillis
}

/** Id of the device's current time zone, for example `Europe/Berlin`. */
expect fun systemZoneId(): String

/**
 * Epoch millis of local midnight in [zoneId] for the day that contains [epochMillis],
 * moved by [dayOffset] calendar days.
 */
expect fun startOfDayMillis(epochMillis: Long, zoneId: String, dayOffset: Int = 0): Long

/** Returns the local calendar day in [zoneId] that contains [epochMillis]. */
fun dayRangeContaining(epochMillis: Long, zoneId: String): DayRange =
    DayRange(
        startMillis = startOfDayMillis(epochMillis, zoneId),
        endMillis = startOfDayMillis(epochMillis, zoneId, dayOffset = 1),
    )

/** The calendar date in [zoneId] of [epochMillis]. */
expect fun localDateOf(epochMillis: Long, zoneId: String): LocalDateParts
