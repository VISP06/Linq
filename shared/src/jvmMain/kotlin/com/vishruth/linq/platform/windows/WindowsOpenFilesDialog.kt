package com.vishruth.linq.platform.windows

import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.warn
import com.vishruth.linq.platform.AwtOpenFilesDialog
import com.vishruth.linq.platform.FilesPicker
import com.vishruth.linq.ui.Strings
import java.awt.Frame
import java.io.File

/**
 * The modern Windows multi-select open dialog for the paperclip button, modal to [owner]. Falls back to [fallback]
 * (the AWT dialog) when the native dialog cannot be used. Blocks the calling thread.
 */
class WindowsOpenFilesDialog(
    private val owner: () -> Frame?,
    private val logger: Logger,
    private val fallback: FilesPicker = AwtOpenFilesDialog(owner),
) : FilesPicker {
    override fun pick(): List<File> {
        if (!isWindows) return fallback.pick()
        return try {
            WindowsFileDialogs.openFiles(windowHandle(owner()), Strings.PICK_FILES_TITLE)
        } catch (e: ComException) {
            logger.warn(TAG, "Native open dialog failed (HRESULT 0x${e.hresult.toUInt().toString(16)}), using the AWT dialog")
            fallback.pick()
        } catch (e: LinkageError) {
            logger.warn(TAG, "Native open dialog unavailable (${e::class.simpleName}), using the AWT dialog")
            fallback.pick()
        }
    }

    private companion object {
        const val TAG = "OpenDialog"
    }
}