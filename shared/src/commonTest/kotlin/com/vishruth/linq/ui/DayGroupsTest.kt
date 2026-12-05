package com.vishruth.linq.ui

import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.ui.history.dayLabel
import com.vishruth.linq.ui.history.groupByDay
import kotlin.test.Test
import kotlin.test.assertEquals

class DayGroupsTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val midnightUtcMar11 = 1_710_115_200_000L

    private fun item(id: String, createdAt: Long) =
        Item(id = id, createdAt = createdAt, source = DeviceSource.LAPTOP, type = ItemType.TEXT, text = id)

    @Test
    fun labelsAreTodayYesterdayThenMonthAndDay() {
        val now = midnightUtcMar11 + 10 * hour
        assertEquals("Today", dayLabel(midnightUtcMar11, now, "UTC"))
        assertEquals("Yesterday", dayLabel(midnightUtcMar11 - day, now, "UTC"))
        assertEquals("Mar 9", dayLabel(midnightUtcMar11 - 2 * day, now, "UTC"))
        assertEquals("Jan 1", dayLabel(midnightUtcMar11 - 70 * day, now, "UTC"))
        assertEquals("Dec 31, 2023", dayLabel(midnightUtcMar11 - 71 * day, now, "UTC"))
    }

    @Test
    fun groupsNewestDayFirstAndNewestItemFirstWithinADay() {
        val now = midnightUtcMar11 + 10 * hour
        val items = listOf(
            item("y-early", midnightUtcMar11 - day + hour),
            item("old", midnightUtcMar11 - 3 * day + 5 * hour),
            item("y-late", midnightUtcMar11 - 1),
            item("y-mid", midnightUtcMar11 - 12 * hour),
        )
        val groups = groupByDay(items, now, "UTC")
        assertEquals(listOf("Yesterday", "Mar 8"), groups.map { it.label })
        assertEquals(listOf(midnightUtcMar11 - day, midnightUtcMar11 - 3 * day), groups.map { it.dayStartMillis })
        assertEquals(listOf("y-late", "y-mid", "y-early"), groups[0].items.map { it.id })
        assertEquals(listOf("old"), groups[1].items.map { it.id })
    }

    @Test
    fun emptyListHasNoGroups() {
        assertEquals(emptyList(), groupByDay(emptyList(), midnightUtcMar11, "UTC"))
    }

    @Test
    fun groupsByLocalDayNotUtcDay() {
        val now = midnightUtcMar11 + 10 * hour
        val items = listOf(item("a", midnightUtcMar11 - 2 * hour), item("b", midnightUtcMar11 + 2 * hour))
        assertEquals(listOf("Today", "Yesterday"), groupByDay(items, now, "UTC").map { it.label })
        val kolkata = groupByDay(items, now, "Asia/Kolkata")
        assertEquals(listOf("Today"), kolkata.map { it.label })
        assertEquals(listOf("b", "a"), kolkata.single().items.map { it.id })
    }

    @Test
    fun springForwardDayKeepsItsItemsTogether() {
        // 2024-03-10 in Los Angeles has 23 hours (02:00 PST jumps to 03:00 PDT).
        val zone = "America/Los_Angeles"
        val startMar10 = 1_710_057_600_000L
        val items = listOf(
            item("mar10-0030-pst", 1_710_059_400_000L),
            item("mar10-2330-pdt", 1_710_138_600_000L),
            item("mar11-0030-pdt", 1_710_142_200_000L),
        )
        val groups = groupByDay(items, nowMillis = 1_710_270_000_000L, zoneId = zone)
        assertEquals(listOf("Yesterday", "Mar 10"), groups.map { it.label })
        assertEquals(listOf("mar11-0030-pdt"), groups[0].items.map { it.id })
        assertEquals(listOf("mar10-2330-pdt", "mar10-0030-pst"), groups[1].items.map { it.id })
        assertEquals(startMar10, groups[1].dayStartMillis)
        assertEquals(startMar10 + 23 * hour, groups[0].dayStartMillis)
    }

    @Test
    fun fallBackDayKeepsItsItemsTogether() {
        // 2024-10-27 in Berlin has 25 hours (03:00 CEST falls back to 02:00 CET).
        val zone = "Europe/Berlin"
        val startOct27 = 1_729_980_000_000L
        val items = listOf(
            item("oct26-2330", 1_729_978_200_000L),
            item("oct27-0030-cest", 1_729_981_800_000L),
            item("oct27-2330-cet", 1_730_068_200_000L),
        )
        val groups = groupByDay(items, nowMillis = 1_730_106_000_000L, zoneId = zone)
        assertEquals(listOf("Yesterday", "Oct 26"), groups.map { it.label })
        assertEquals(listOf("oct27-2330-cet", "oct27-0030-cest"), groups[0].items.map { it.id })
        assertEquals(startOct27, groups[0].dayStartMillis)
        assertEquals(listOf("oct26-2330"), groups[1].items.map { it.id })
    }
}
