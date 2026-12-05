package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.model.Item
import com.vishruth.linq.platform.ImageClipboard
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream

/**
 * Copy Image on the desktop: decodes the stored file and puts it on the Windows clipboard. The pixel hash is
 * recorded in [ownWrites] first, so the clipboard watcher does not send the image back.
 */
class DesktopImageClipboard(
    private val fileStore: FileStore,
    private val sink: ClipboardSink,
    private val ownWrites: OwnWriteRegistry,
    private val dispatcher: CoroutineDispatcher,
) : ImageClipboard {
    override suspend fun copyImage(item: Item): AppResult<Unit> = withContext(dispatcher) {
        val path = item.localPath ?: return@withContext AppResult.Failure(AppError("The image is not here yet"))
        val source = when (val opened = fileStore.open(path)) {
            is AppResult.Success -> opened.value
            is AppResult.Failure -> return@withContext opened
        }
        val image = source.use { ClipboardImages.decode(it.asInputStream()) }
            ?: return@withContext AppResult.Failure(AppError("The image could not be read"))
        ownWrites.recordHash(ClipboardImages.pixelHash(image))
        if (sink.writeImage(image)) AppResult.Success(Unit) else AppResult.Failure(AppError("The clipboard is busy"))
    }
}
