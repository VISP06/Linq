package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class IncomingClipboardApplierTest {
    private val now = 10_000_000L
    private val incoming = MutableSharedFlow<List<Item>>(extraBufferCapacity = 8)
    private val autoCopy = MutableStateFlow(true)
    private val written = mutableListOf<String>()
    private val writtenImages = mutableListOf<java.awt.image.BufferedImage>()
    private val sink = object : ClipboardSink {
        override fun writeText(text: String): Boolean {
            written += text
            return true
        }

        override fun writeImage(image: java.awt.image.BufferedImage): Boolean {
            writtenImages += image
            return true
        }
    }
    private val files = FakeFileStore()
    private val registry = OwnWriteRegistry(Clock { now })

    private suspend fun TestScope.started() {
        IncomingClipboardApplier(
            incoming, autoCopy, sink, registry, files, Clock { now }, backgroundScope,
            UnconfinedTestDispatcher(testScheduler), ConsoleLogger,
        ).start()
        runCurrent()
    }

    private fun item(id: String, createdAt: Long, type: ItemType = ItemType.TEXT, text: String = "text $id") =
        Item(id, createdAt, DeviceSource.PHONE, type, text = text)

    @Test
    fun theNewestFreshTextOfABatchIsCopiedAndMarkedAsOwn() = runTest {
        started()
        incoming.emit(listOf(item("a", now - 3_000), item("c", now - 1_000, ItemType.LINK, "https://c.example"), item("b", now - 2_000)))
        runCurrent()
        assertEquals(listOf("https://c.example"), written)
        assertTrue(registry.isOwn(sha256Of("https://c.example")))
    }

    @Test
    fun itemsOlderThanTwoMinutesAreNotCopied() = runTest {
        started()
        incoming.emit(listOf(item("old", now - IncomingClipboardApplier.MAX_AGE_MILLIS - 1)))
        runCurrent()
        assertTrue(written.isEmpty())
        incoming.emit(listOf(item("edge", now - IncomingClipboardApplier.MAX_AGE_MILLIS)))
        runCurrent()
        assertEquals(listOf("text edge"), written)
    }

    @Test
    fun nothingIsCopiedWhenTheSettingIsOff() = runTest {
        started()
        autoCopy.value = false
        incoming.emit(listOf(item("a", now)))
        runCurrent()
        assertTrue(written.isEmpty())
        assertFalse(registry.isOwn(sha256Of("text a")))
        autoCopy.value = true
        incoming.emit(listOf(item("b", now)))
        runCurrent()
        assertEquals(listOf("text b"), written)
    }

    private suspend fun imageItem(id: String, createdAt: Long): Item {
        val buffered = java.awt.image.BufferedImage(8, 6, java.awt.image.BufferedImage.TYPE_INT_ARGB).apply { setRGB(2, 2, 0x44112233) }
        val png = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(buffered, "png", it) }.toByteArray()
        files.save(id, "$id.png", "image/png", kotlinx.io.Buffer().apply { write(png) })
        return item(id, createdAt, ItemType.IMAGE).copy(text = null, localPath = "$id/$id.png", fileStatus = FileStatus.READY)
    }

    @Test
    fun aNewestImageIsCopiedAsAnImageAndMarkedAsOwn() = runTest {
        started()
        val picture = imageItem("img", now - 500)
        incoming.emit(listOf(item("older text", now - 1_000), picture))
        runCurrent()
        assertTrue(written.isEmpty())
        val image = writtenImages.single()
        assertEquals(8, image.width)
        assertTrue(registry.isOwn(ClipboardImages.pixelHash(image)))
    }

    @Test
    fun aNewerTextBeatsAnOlderImage() = runTest {
        started()
        incoming.emit(listOf(imageItem("img", now - 2_000), item("text", now - 100)))
        runCurrent()
        assertEquals(listOf("text text"), written)
        assertTrue(writtenImages.isEmpty())
    }

    @Test
    fun tombstonesAndFilesAreNotCopied() = runTest {
        started()
        incoming.emit(listOf(item("i", now, ItemType.IMAGE), item("d", now).copy(deletedAt = now, text = null)))
        runCurrent()
        assertTrue(written.isEmpty())
    }
}
