package com.vishruth.linq.platform.clipboard

import java.awt.HeadlessException
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.ClipboardOwner
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.IOException

/**
 * The system clipboard through `java.awt.datatransfer`. Non-blank text wins over an image (Excel cells, browser
 * selections carry both); a file list (copied in Explorer) reads as [ClipboardRead.Empty] until M9.
 */
class AwtClipboard(
    private val privateDetector: PrivateClipboardDetector,
    private val clipboard: () -> Clipboard = { Toolkit.getDefaultToolkit().systemClipboard },
) : ClipboardSource, ClipboardSink {
    override fun read(): ClipboardRead = try {
        when (privateDetector.isPrivate()) {
            true -> ClipboardRead.Excluded
            null -> ClipboardRead.Busy
            false -> readContent()
        }
    } catch (_: IllegalStateException) {
        ClipboardRead.Busy
    } catch (_: UnsupportedFlavorException) {
        ClipboardRead.Empty
    } catch (_: IOException) {
        ClipboardRead.Error
    } catch (_: HeadlessException) {
        ClipboardRead.Error
    }

    override fun writeText(text: String): Boolean = try {
        val selection = StringSelection(text)
        clipboard().setContents(selection, selection)
        true
    } catch (_: IllegalStateException) {
        false
    } catch (_: HeadlessException) {
        false
    }

    override fun writeImage(image: BufferedImage): Boolean = try {
        val selection = ImageSelection(image)
        clipboard().setContents(selection, selection)
        true
    } catch (_: IllegalStateException) {
        false
    } catch (_: HeadlessException) {
        false
    }

    private fun readContent(): ClipboardRead {
        val board = clipboard()
        if (board.isDataFlavorAvailable(DataFlavor.javaFileListFlavor)) return ClipboardRead.Empty
        val text = if (board.isDataFlavorAvailable(DataFlavor.stringFlavor)) board.getData(DataFlavor.stringFlavor) as? String else null
        if (text != null && text.isNotBlank()) return ClipboardRead.Text(text)
        if (board.isDataFlavorAvailable(DataFlavor.imageFlavor)) {
            val image = board.getData(DataFlavor.imageFlavor) as? Image ?: return ClipboardRead.Empty
            return ClipboardImages.encode(image)
        }
        return text?.let { ClipboardRead.Text(it) } ?: ClipboardRead.Empty
    }

    /** An image on the clipboard that also owns itself (so Windows keeps it after the write). */
    private class ImageSelection(private val image: BufferedImage) : Transferable, ClipboardOwner {
        override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)

        override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.imageFlavor

        override fun getTransferData(flavor: DataFlavor): Any {
            if (flavor != DataFlavor.imageFlavor) throw UnsupportedFlavorException(flavor)
            return image
        }

        override fun lostOwnership(clipboard: Clipboard?, contents: Transferable?) = Unit
    }
}
