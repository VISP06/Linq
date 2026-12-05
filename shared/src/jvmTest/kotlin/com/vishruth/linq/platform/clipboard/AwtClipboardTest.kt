package com.vishruth.linq.platform.clipboard

import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Uses a private in-memory AWT [Clipboard], never the real system clipboard. */
class AwtClipboardTest {
    private val board = Clipboard("test")
    private var privateFlag: Boolean? = false
    private val clipboard = AwtClipboard({ privateFlag }, { board })

    @Test
    fun readsAndWritesText() {
        assertEquals(ClipboardRead.Empty, clipboard.read())
        assertTrue(clipboard.writeText("hello"))
        assertEquals(ClipboardRead.Text("hello"), clipboard.read())
    }

    private fun transferable(vararg flavors: Pair<DataFlavor, Any>): Transferable = object : Transferable {
        override fun getTransferDataFlavors(): Array<DataFlavor> = flavors.map { it.first }.toTypedArray()
        override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavors.any { it.first == flavor }
        override fun getTransferData(flavor: DataFlavor): Any =
            flavors.firstOrNull { it.first == flavor }?.second ?: throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
    }

    private fun picture(width: Int = 30, height: Int = 20): java.awt.image.BufferedImage =
        java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB).apply { setRGB(1, 1, 0x7F00FF00) }

    @Test
    fun anImageIsReadAsPngWithAPixelHash() {
        board.setContents(transferable(DataFlavor.imageFlavor to picture()), null)
        val read = clipboard.read() as ClipboardRead.Image
        assertEquals(30, read.width)
        assertEquals(20, read.height)
        val decoded = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(read.png))
        assertEquals(ClipboardImages.pixelHash(picture()), ClipboardImages.pixelHash(requireNotNull(ClipboardImages.toBufferedImage(decoded))))
        assertEquals(ClipboardImages.pixelHash(picture()), read.pixelHash)
    }

    @Test
    fun nonBlankTextWinsOverAnImageButBlankTextDoesNot() {
        board.setContents(transferable(DataFlavor.stringFlavor to "cell A1", DataFlavor.imageFlavor to picture()), null)
        assertEquals(ClipboardRead.Text("cell A1"), clipboard.read())
        board.setContents(transferable(DataFlavor.stringFlavor to "  ", DataFlavor.imageFlavor to picture()), null)
        assertTrue(clipboard.read() is ClipboardRead.Image)
    }

    @Test
    fun copiedFilesAreIgnoredUntilM9() {
        board.setContents(transferable(DataFlavor.javaFileListFlavor to listOf(java.io.File("a.txt")), DataFlavor.stringFlavor to "a.txt"), null)
        assertEquals(ClipboardRead.Empty, clipboard.read())
    }

    @Test
    fun hugeImagesAreReportedWithoutEncoding() {
        val huge = object : java.awt.Image() {
            override fun getWidth(observer: java.awt.image.ImageObserver?) = 20_000
            override fun getHeight(observer: java.awt.image.ImageObserver?) = 10_000
            override fun getSource(): java.awt.image.ImageProducer = throw UnsupportedOperationException()
            override fun getGraphics(): java.awt.Graphics = throw UnsupportedOperationException()
            override fun getProperty(name: String?, observer: java.awt.image.ImageObserver?): Any? = null
        }
        val read = ClipboardImages.encode(huge) as ClipboardRead.ImageTooLarge
        assertEquals(200_000_000L, read.pixels)
        assertEquals(null, read.pngBytes)
    }

    @Test
    fun writtenImagesCanBeReadBack() {
        assertTrue(clipboard.writeImage(picture()))
        assertTrue(clipboard.read() is ClipboardRead.Image)
    }

    @Test
    fun nonTextContentIsEmpty() {
        board.setContents(
            object : Transferable {
                override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)
                override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.imageFlavor
                override fun getTransferData(flavor: DataFlavor): Any = throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
            },
            null,
        )
        assertEquals(ClipboardRead.Empty, clipboard.read())
    }

    @Test
    fun privateContentIsExcludedAndUnknownIsBusy() {
        board.setContents(StringSelection("secret"), null)
        privateFlag = true
        assertEquals(ClipboardRead.Excluded, clipboard.read())
        privateFlag = null
        assertEquals(ClipboardRead.Busy, clipboard.read())
    }

    @Test
    fun aLockedClipboardIsBusyAndNeverThrows() {
        val locked = object : Clipboard("locked") {
            override fun isDataFlavorAvailable(flavor: DataFlavor): Boolean = throw IllegalStateException("cannot open system clipboard")
            override fun setContents(contents: Transferable?, owner: java.awt.datatransfer.ClipboardOwner?) =
                throw IllegalStateException("cannot open system clipboard")
        }
        val busy = AwtClipboard({ false }, { locked })
        assertEquals(ClipboardRead.Busy, busy.read())
        assertFalse(busy.writeText("x"))
    }

    @Test
    fun readTextNeverShowsTheContentInToString() {
        assertFalse(ClipboardRead.Text("password123").toString().contains("password123"))
    }
}
