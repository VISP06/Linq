package com.vishruth.linq.platform

import android.content.ClipData
import android.content.Context
import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.model.Item
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import android.content.ClipboardManager as SystemClipboardManager

/**
 * Copy Image on the phone: puts the FileProvider URI of the stored image on the clipboard, so pasting apps read
 * the bytes through the provider (the clipboard grants them read access).
 */
class AndroidImageClipboard(
    context: Context,
    private val files: StoredFiles,
    private val dispatcher: CoroutineDispatcher,
) : ImageClipboard {
    private val appContext = context.applicationContext

    override suspend fun copyImage(item: Item): AppResult<Unit> = withContext(dispatcher) {
        val path = item.localPath ?: return@withContext AppResult.Failure(AppError("The image is not here yet"))
        val uri = files.contentUriFor(path) ?: return@withContext AppResult.Failure(AppError("The image file is missing"))
        val manager = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? SystemClipboardManager
            ?: return@withContext AppResult.Failure(AppError("No clipboard"))
        try {
            manager.setPrimaryClip(ClipData.newUri(appContext.contentResolver, CLIP_LABEL, uri))
            AppResult.Success(Unit)
        } catch (e: SecurityException) {
            AppResult.Failure(AppError("The clipboard refused the image", e))
        }
    }

    private companion object {
        const val CLIP_LABEL = "image"
    }
}
