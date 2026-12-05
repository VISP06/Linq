package com.vishruth.linq.ui.history

import com.vishruth.linq.core.localDateOf
import com.vishruth.linq.core.startOfDayMillis
import com.vishruth.linq.model.Item
import com.vishruth.linq.ui.Strings

/** The items of one local day, newest first, with the header shown above them. */
data class DayGroup(val dayStartMillis: Long, val label: String, val items: List<Item>)

/**
 * Groups [items] by the local day of `createdAt` in [zoneId], newest day first and newest item first within a
 * day. Headers: "Today", "Yesterday", then "Dec 4" for this year and "Dec 4, 2025" for older years.
 */
fun groupByDay(items: List<Item>, nowMillis: Long, zoneId: String): List<DayGroup> =
    items.groupBy { startOfDayMillis(it.createdAt, zoneId) }
        .toSortedMap(compareByDescending { it })
        .map { (dayStart, dayItems) -> DayGroup(dayStart, dayLabel(dayStart, nowMillis, zoneId), dayItems.sortedByDescending { it.createdAt }) }

/** The header for the local day starting at [dayStartMillis], seen at [nowMillis]. */
fun dayLabel(dayStartMillis: Long, nowMillis: Long, zoneId: String): String {
    val today = startOfDayMillis(nowMillis, zoneId)
    return when (dayStartMillis) {
        today -> Strings.TODAY
        startOfDayMillis(nowMillis, zoneId, dayOffset = -1) -> Strings.YESTERDAY
        else -> {
            val date = localDateOf(dayStartMillis, zoneId)
            val sameYear = date.year == localDateOf(nowMillis, zoneId).year
            Strings.dayHeader(Strings.MONTHS[date.month - 1], date.day, if (sameYear) null else date.year)
        }
    }
}
