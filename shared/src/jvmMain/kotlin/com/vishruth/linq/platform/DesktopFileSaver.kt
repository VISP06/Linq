package com.vishruth.linq.platform

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.model.Item
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream

/**
 * Save on the desktop: asks for a location with [picker] (on [dispatcher], never the UI thread), then streams the
 * stored file to a temp file next to the target and moves it into place.
 */
class DesktopFileSaver(
    private val fileStore: FileStore,
    private val picker: SaveLocationPicker,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : FileSaver {
    override suspend fun save(item: Item): SaveResult = withContext(dispatcher) {
        val path = item.localPath ?: return@withContext SaveResult.Failed
        val target = picker.pick(item.fileName ?: File(path).name) ?: return@withContext SaveResult.Cancelled
        val source = (fileStore.open(path) as? AppResult.Success)?.value ?: return@withContext SaveResult.Failed
        val temp = File(target.absoluteFile.parentFile, ".${target.name}.linq-part")
        try {
            source.use { input -> temp.outputStream().use { output -> input.asInputStream().copyTo(output) } }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            logger.info(TAG, "Saved item id=${item.id}")
            SaveResult.Saved(target.absoluteFile.parent)
        } catch (e: IOException) {
            failed(item, temp, e)
        } catch (e: SecurityException) {
            failed(item, temp, e)
        }
    }

    private fun failed(item: Item, temp: File, error: Exception): SaveResult {
        temp.delete()
        logger.warn(TAG, "Save failed for item id=${item.id}: ${error::class.simpleName}")
        return SaveResult.Failed
    }

    private companion object {
        const val TAG = "Save"
    }
}
