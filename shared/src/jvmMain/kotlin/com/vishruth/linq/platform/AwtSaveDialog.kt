package com.vishruth.linq.platform

import com.vishruth.linq.ui.Strings
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * The native Windows save dialog (it asks before overwriting), parented to [owner] so it opens in front of the Linq
 * window. Opens in [defaultDir] (Downloads) with the suggested name filled in. Must be called off the AWT event
 * thread; it blocks until the user closes it.
 */
class AwtSaveDialog(
    private val owner: () -> Frame?,
    private val defaultDir: () -> File = ::downloadsDir,
) : SaveLocationPicker {
    override fun pick(suggestedName: String): File? {
        val dialog = FileDialog(owner(), Strings.SAVE_DIALOG_TITLE, FileDialog.SAVE)
        try {
            val dir = defaultDir()
            if (dir.isDirectory) dialog.directory = dir.absolutePath
            dialog.file = suggestedName
            dialog.isVisible = true
            val name = dialog.file ?: return null
            val directory = dialog.directory ?: return null
            return File(directory, name)
        } finally {
            dialog.dispose()
        }
    }

    companion object {
        /** `%USERPROFILE%\Downloads`, or the home folder when it does not exist. */
        fun downloadsDir(): File {
            val home = File(System.getProperty("user.home"))
            return File(home, "Downloads").takeIf { it.isDirectory } ?: home
        }
    }
}
