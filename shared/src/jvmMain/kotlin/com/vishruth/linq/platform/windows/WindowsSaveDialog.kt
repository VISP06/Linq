package com.vishruth.linq.platform.windows

import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.warn
import com.vishruth.linq.platform.AwtSaveDialog
import com.vishruth.linq.platform.SaveLocationPicker
import com.vishruth.linq.platform.SaveRequest
import com.vishruth.linq.ui.Strings
import java.awt.Frame
import java.io.File

/**
 * The modern Windows save dialog: modal to [owner] (it opens in front of Linq), opens in [defaultDir] (Downloads),
 * with the suggested name, the file's own type first in the type list, a default extension and the native "replace
 * it?" prompt. Falls back to [fallback] (the AWT dialog) when the native dialog cannot be used. Blocks the calling
 * thread; never call it on the AWT event thread.
 */
class WindowsSaveDialog(
    private val owner: () -> Frame?,
    private val logger: Logger,
    private val defaultDir: () -> File = AwtSaveDialog::downloadsDir,
    private val fallback: SaveLocationPicker = AwtSaveDialog(owner, defaultDir),
) : SaveLocationPicker {
    override fun pick(request: SaveRequest): File? {
        if (!isWindows) return fallback.pick(request)
        return try {
            WindowsFileDialogs.save(windowHandle(owner()), Strings.SAVE_DIALOG_TITLE, request, defaultDir())
        } catch (e: ComException) {
            logger.warn(TAG, "Native save dialog failed (HRESULT 0x${e.hresult.toUInt().toString(16)}), using the AWT dialog")
            fallback.pick(request)
        } catch (e: LinkageError) {
            logger.warn(TAG, "Native save dialog unavailable (${e::class.simpleName}), using the AWT dialog")
            fallback.pick(request)
        }
    }

    private companion object {
        const val TAG = "SaveDialog"
    }
}