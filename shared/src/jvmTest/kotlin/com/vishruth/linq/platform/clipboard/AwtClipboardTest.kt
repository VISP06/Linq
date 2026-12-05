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
        assertEquals(ClipboardRead.Empty, clipboard.readText())
        assertTrue(clipboard.writeText("hello"))
        assertEquals(ClipboardRead.Text("hello"), clipboard.readText())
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
        assertEquals(ClipboardRead.Empty, clipboard.readText())
    }

    @Test
    fun privateContentIsExcludedAndUnknownIsBusy() {
        board.setContents(StringSelection("secret"), null)
        privateFlag = true
        assertEquals(ClipboardRead.Excluded, clipboard.readText())
        privateFlag = null
        assertEquals(ClipboardRead.Busy, clipboard.readText())
    }

    @Test
    fun aLockedClipboardIsBusyAndNeverThrows() {
        val locked = object : Clipboard("locked") {
            override fun isDataFlavorAvailable(flavor: DataFlavor): Boolean = throw IllegalStateException("cannot open system clipboard")
            override fun setContents(contents: Transferable?, owner: java.awt.datatransfer.ClipboardOwner?) =
                throw IllegalStateException("cannot open system clipboard")
        }
        val busy = AwtClipboard({ false }, { locked })
        assertEquals(ClipboardRead.Busy, busy.readText())
        assertFalse(busy.writeText("x"))
    }

    @Test
    fun readTextNeverShowsTheContentInToString() {
        assertFalse(ClipboardRead.Text("password123").toString().contains("password123"))
    }
}
