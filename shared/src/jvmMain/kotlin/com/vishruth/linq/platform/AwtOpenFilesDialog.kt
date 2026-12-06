package com.vishruth.linq.platform

import com.vishruth.linq.ui.Strings
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** The AWT multi-select open dialog, parented to [owner]; the fallback of the modern Windows dialog. */
class AwtOpenFilesDialog(private val owner: () -> Frame?) : FilesPicker {
    override fun pick(): List<File> {
        val dialog = FileDialog(owner(), Strings.PICK_FILES_TITLE, FileDialog.LOAD)
        try {
            dialog.isMultipleMode = true
            dialog.isVisible = true
            return dialog.files.orEmpty().toList()
        } finally {
            dialog.dispose()
        }
    }
}
