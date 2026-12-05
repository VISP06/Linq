package com.vishruth.linq.platform

import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.platform.notify.NotificationPlanner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationPlannerTest {
    private fun item(id: String, text: String = "text $id", createdAt: Long = 1, type: ItemType = ItemType.TEXT) =
        Item(id, createdAt, DeviceSource.LAPTOP, type, text = text)

    private fun plan(vararg items: Item, foreground: Boolean = false, active: List<Int> = emptyList()) =
        NotificationPlanner.plan(items.toList(), "LAPTOP-1", foreground, active)

    private fun id(itemId: String) = NotificationPlanner.notificationIdFor(itemId)

    @Test
    fun nothingIsShownWhileTheAppIsInTheForeground() {
        val result = plan(item("a"), foreground = true, active = listOf(5000))
        assertTrue(result.isEmpty)
        assertEquals(listOf(5000), result.activeIds)
    }

    @Test
    fun oneItemGetsOneNotification() {
        val result = plan(item("a", "hello"))
        val single = result.items.single()
        assertEquals("From LAPTOP-1", single.title)
        assertEquals("hello", single.preview)
        assertEquals("a", single.itemId)
        assertEquals(id("a"), single.notificationId)
        assertNull(single.linkUrl)
        assertNull(result.summaryCount)
        assertFalse(result.showGroupSummary)
    }

    @Test
    fun upToThreeItemsAreShownIndividuallyNewestFirstAndGrouped() {
        val result = plan(item("a", createdAt = 1), item("c", createdAt = 3), item("b", createdAt = 2))
        assertEquals(listOf("c", "b", "a"), result.items.map { it.itemId })
        assertEquals(listOf(id("c"), id("b"), id("a")), result.activeIds)
        assertTrue(result.showGroupSummary)
        assertNull(result.summaryCount)
    }

    @Test
    fun moreThanThreeBecomeOneSummary() {
        val result = plan(item("a"), item("b"), item("c"), item("d"))
        assertEquals(4, result.summaryCount)
        assertTrue(result.items.isEmpty())
        assertEquals(6, plan(*(1..6).map { item("x$it") }.toTypedArray()).summaryCount)
    }

    @Test
    fun atMostFiveItemNotificationsStayActive() {
        val active = (1..5).map { id("old$it") }
        val result = plan(item("n1", createdAt = 1), item("n2", createdAt = 2), active = active)
        assertEquals(listOf(id("n2"), id("n1")) + active.take(3), result.activeIds)
        assertEquals(active.drop(3), result.cancelIds)
    }

    @Test
    fun aRepeatedItemDoesNotDuplicateItsId() {
        val result = plan(item("a"), active = listOf(id("a"), id("b")))
        assertEquals(listOf(id("a"), id("b")), result.activeIds)
        assertTrue(result.cancelIds.isEmpty())
    }

    @Test
    fun linksGetTheirUrl() {
        val result = plan(item("l", " https://example.com/x ", type = ItemType.LINK))
        assertEquals("https://example.com/x", result.items.single().linkUrl)
    }

    @Test
    fun previewIsOneLineAndTruncatedTo100AndBigTextTo500() {
        val long = "line one\n\nline two " + "x".repeat(1_000)
        val notification = plan(item("a", long)).items.single()
        assertEquals(NotificationPlanner.PREVIEW_LENGTH, notification.preview.length)
        assertTrue(notification.preview.startsWith("line one line two "))
        assertTrue(notification.preview.endsWith("\u2026"))
        assertEquals(NotificationPlanner.BIG_TEXT_LENGTH, notification.bigText.length)
        assertTrue(notification.bigText.startsWith("line one\n\nline two"))
        assertEquals("short", NotificationPlanner.truncate("  short  ", 100, singleLine = true))
    }

    @Test
    fun idsAreStableAndOutsideTheReservedRange() {
        val ids = (1..1_000).map { id("item-$it") }
        assertEquals(ids, (1..1_000).map { id("item-$it") })
        assertTrue(ids.all { it >= NotificationPlanner.FIRST_ITEM_ID })
        assertEquals(id("0b7e5c9e-1a2b-4c3d-8e9f-0123456789ab"), id("0b7e5c9e-1a2b-4c3d-8e9f-0123456789ab"))
    }

    @Test
    fun tombstonesAndFilesAreIgnored() {
        val deleted = item("d").copy(deletedAt = 5, text = null)
        val image = item("i", type = ItemType.IMAGE)
        assertTrue(plan(deleted, image).isEmpty)
    }
}
