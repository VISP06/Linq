package com.vishruth.linq.platform

import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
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
        val deletedImage = image("di").copy(deletedAt = 5)
        val missingFile = item("f", text = "", type = ItemType.FILE).copy(text = null, fileName = "a.pdf", fileStatus = FileStatus.MISSING)
        val missingImage = image("mi").copy(fileStatus = FileStatus.MISSING)
        assertTrue(plan(deleted, deletedImage, missingFile, missingImage).isEmpty)
    }

    private fun image(id: String, name: String? = "Screenshot 2025-01-02 10-00-00.png", size: Long? = 2_411_725, createdAt: Long = 1) =
        Item(id, createdAt, DeviceSource.LAPTOP, ItemType.IMAGE, fileName = name, mimeType = "image/png", sizeBytes = size, fileStatus = FileStatus.READY)

    @Test
    fun anImageShowsItsNameAndSizeWithACopyImageAction() {
        val single = plan(image("i")).items.single()
        assertEquals("Image from LAPTOP-1", single.title)
        assertEquals("Screenshot 2025-01-02 10-00-00.png, 2.3 MB", single.preview)
        assertEquals(single.preview, single.bigText)
        assertTrue(single.isImage)
        assertNull(single.linkUrl)
        assertFalse(plan(item("t")).items.single().isImage)
    }

    @Test
    fun anImageWithoutNameOrSizeStillHasText() {
        assertEquals("Image", plan(image("i", name = null, size = null)).items.single().preview)
        val long = "p".repeat(300) + ".png"
        assertEquals(NotificationPlanner.PREVIEW_LENGTH, plan(image("j", name = long, size = null)).items.single().preview.length)
    }

    @Test
    fun mixedBatchesAreCountedTogether() {
        val few = plan(item("t", createdAt = 1), image("i", createdAt = 3), item("l", "https://x.example", 2, ItemType.LINK))
        assertEquals(listOf("i", "l", "t"), few.items.map { it.itemId })
        assertTrue(few.showGroupSummary)
        val many = plan(item("a"), image("b"), image("c"), item("d"))
        assertEquals(4, many.summaryCount)
        assertTrue(plan(image("i"), foreground = true).isEmpty)
    }

    private fun file(id: String, name: String? = "Quarterly report.pdf", size: Long? = 1_468_006, createdAt: Long = 1) = Item(
        id, createdAt, DeviceSource.LAPTOP, ItemType.FILE,
        fileName = name, mimeType = "application/pdf", sizeBytes = size, fileStatus = FileStatus.READY,
    )

    @Test
    fun aReadyFileShowsItsNameAndSizeWithoutACopyAction() {
        val single = plan(file("f")).items.single()
        assertEquals("File from LAPTOP-1", single.title)
        assertEquals("Quarterly report.pdf, 1.4 MB", single.preview)
        assertTrue(single.isFile)
        assertFalse(single.isImage)
        assertNull(single.linkUrl)
        assertEquals("File", plan(file("g", name = null, size = null)).items.single().preview)
    }

    @Test
    fun filesCountTogetherWithTextAndImages() {
        val few = plan(item("t", createdAt = 1), file("f", createdAt = 3), image("i", createdAt = 2))
        assertEquals(listOf("f", "i", "t"), few.items.map { it.itemId })
        assertEquals(4, plan(file("a"), file("b"), image("c"), item("d")).summaryCount)
    }
}