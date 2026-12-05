package com.vishruth.linq.platform

import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.io.IOException

/** The Windows clipboard through AWT. A busy clipboard counts as [PasteKind.OTHER]. */
class AwtPasteSource(private val clipboard: () -> Clipboard = { Toolkit.getDefaultToolkit().systemClipboard }) : PasteSource {
    override fun kind(): PasteKind = try {
        val board = clipboard()
        when {
            board.isDataFlavorAvailable(DataFlavor.javaFileListFlavor) -> PasteKind.FILES
            board.isDataFlavorAvailable(DataFlavor.stringFlavor) -> PasteKind.OTHER
            board.isDataFlavorAvailable(DataFlavor.imageFlavor) -> PasteKind.PICTURE
            else -> PasteKind.OTHER
        }
    } catch (_: IllegalStateException) {
        PasteKind.OTHER
    }

    override fun read(): PasteContent = try {
        val board = clipboard()
        when (kind()) {
            PasteKind.FILES -> {
                val list = board.getData(DataFlavor.javaFileListFlavor) as? List<*>
                PasteContent.Files(list.orEmpty().filterIsInstance<File>())
            }
            PasteKind.PICTURE -> (board.getData(DataFlavor.imageFlavor) as? Image)?.let { PasteContent.Picture(it) } ?: PasteContent.Other
            PasteKind.OTHER -> PasteContent.Other
        }
    } catch (_: IllegalStateException) {
        PasteContent.Other
    } catch (_: UnsupportedFlavorException) {
        PasteContent.Other
    } catch (_: IOException) {
        PasteContent.Other
    }
}
