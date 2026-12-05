package com.vishruth.linq.platform.clipboard

import java.awt.HeadlessException
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.IOException

/** The system clipboard through `java.awt.datatransfer`. Text only; images and files read as [ClipboardRead.Empty]. */
class AwtClipboard(
    private val privateDetector: PrivateClipboardDetector,
    private val clipboard: () -> Clipboard = { Toolkit.getDefaultToolkit().systemClipboard },
) : ClipboardSource, ClipboardSink {
    override fun readText(): ClipboardRead = try {
        when (privateDetector.isPrivate()) {
            true -> ClipboardRead.Excluded
            null -> ClipboardRead.Busy
            false -> readPlainText()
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

    private fun readPlainText(): ClipboardRead {
        val board = clipboard()
        if (!board.isDataFlavorAvailable(DataFlavor.stringFlavor)) return ClipboardRead.Empty
        val text = board.getData(DataFlavor.stringFlavor) as? String ?: return ClipboardRead.Empty
        return ClipboardRead.Text(text)
    }
}
