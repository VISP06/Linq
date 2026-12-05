package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class DesktopImageClipboardTest {
    private val files = FakeFileStore()
    private val registry = OwnWriteRegistry(Clock { 1_000L })
    private val written = mutableListOf<BufferedImage>()
    private var sinkWorks = true
    private val sink = object : ClipboardSink {
        override fun writeText(text: String): Boolean = false

        override fun writeImage(image: BufferedImage): Boolean {
            if (sinkWorks) written += image
            return sinkWorks
        }
    }
    private val clipboard = DesktopImageClipboard(files, sink, registry, Dispatchers.Unconfined)

    private fun storedImage(): Pair<Item, BufferedImage> {
        val image = BufferedImage(4, 3, BufferedImage.TYPE_INT_ARGB).apply { setRGB(1, 1, 0xFF336699.toInt()) }
        val png = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
        files.files["i/i.png"] = png
        val item = Item(
            "i", 1, DeviceSource.PHONE, ItemType.IMAGE,
            fileName = "i.png", localPath = "i/i.png", fileStatus = FileStatus.READY,
        )
        return item to image
    }

    @Test
    fun copiesTheDecodedImageAndRecordsItsPixelHashFirst() = runTest {
        val (item, image) = storedImage()
        assertIs<AppResult.Success<Unit>>(clipboard.copyImage(item))
        val copied = written.single()
        assertEquals(4, copied.width)
        assertEquals(ClipboardImages.pixelHash(ClipboardImages.toBufferedImage(image) ?: image), ClipboardImages.pixelHash(copied))
        assertTrue(registry.isOwn(ClipboardImages.pixelHash(copied)), "the watcher must ignore this write")
    }

    @Test
    fun missingUnreadableOrBusyGiveAFailure() = runTest {
        val (item, _) = storedImage()
        assertIs<AppResult.Failure>(clipboard.copyImage(item.copy(localPath = null)))
        assertIs<AppResult.Failure>(clipboard.copyImage(item.copy(localPath = "gone/x.png")))
        files.files["bad/bad.png"] = "not an image".encodeToByteArray()
        assertIs<AppResult.Failure>(clipboard.copyImage(item.copy(localPath = "bad/bad.png")))
        sinkWorks = false
        assertIs<AppResult.Failure>(clipboard.copyImage(item))
        assertFalse(written.isNotEmpty())
    }
}
