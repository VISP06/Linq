package com.vishruth.linq.platform

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.FileExtensions
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.suggestedFileName
import com.vishruth.linq.data.usableSpaceBytes
import com.vishruth.linq.model.Item
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream

/**
 * Save on the desktop (images and files): asks for a location with [picker] (on [dispatcher], never the UI thread),
 * checks the free space there, streams the stored file to a hidden temp file next to the target and moves it into
 * place. Then it marks the copy as downloaded ([markDownloaded], the Zone.Identifier stream), best effort.
 */
class DesktopFileSaver(
    private val fileStore: FileStore,
    private val picker: SaveLocationPicker,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val freeSpace: (String) -> Long? = ::usableSpaceBytes,
    private val markDownloaded: (File) -> Boolean = ZoneIdentifier::mark,
) : FileSaver {
    override suspend fun save(item: Item): SaveResult = withContext(dispatcher) {
        val path = item.localPath ?: return@withContext SaveResult.Failed
        val suggestedName = suggestedFileName(item, readHead(path))
        val picked = picker.pick(SaveRequest(suggestedName, SaveFilters.forName(suggestedName)))?.absoluteFile
            ?: return@withContext SaveResult.Cancelled
        val folder = picked.parentFile ?: return@withContext SaveResult.Failed
        // The dialog may hand back the name without the extension (Windows hides known extensions); add it back.
        val target = File(folder, FileExtensions.withExtensionOf(picked.name, suggestedName))
        val size = item.sizeBytes ?: fileStore.sizeOf(path) ?: return@withContext SaveResult.Failed
        val free = freeSpace(folder.path)
        if (free != null && free < size + FileStore.SPACE_MARGIN_BYTES) return@withContext SaveResult.NoSpace
        val source = (fileStore.open(path) as? AppResult.Success)?.value ?: return@withContext SaveResult.Failed
        val temp = File(folder, ".${target.name}.linq-part")
        try {
            source.use { input -> Files.newOutputStream(temp.toPath()).use { output -> input.asInputStream().copyTo(output) } }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            val marked = markDownloaded(target)
            logger.info(TAG, "Saved item id=${item.id}, zone mark ${if (marked) "written" else "not written"}")
            SaveResult.Saved(folder.path, target.name)
        } catch (e: AccessDeniedException) {
            failed(item, temp, e, SaveResult.AccessDenied)
        } catch (e: IOException) {
            failed(item, temp, e)
        } catch (e: SecurityException) {
            failed(item, temp, e, SaveResult.AccessDenied)
        }
    }

    /** The first bytes of the stored file, to recognize the type of an old item without extension or MIME type. */
    private suspend fun readHead(path: String): ByteArray? {
        val source = (fileStore.open(path) as? AppResult.Success)?.value ?: return null
        return try {
            source.use { input ->
                val head = ByteArray(FileExtensions.SNIFF_BYTES)
                val read = input.readAtMostTo(head, 0, head.size)
                if (read <= 0) null else head.copyOf(read)
            }
        } catch (e: IOException) {
            logger.warn(TAG, "Could not read the start of a stored file: ${e::class.simpleName}")
            null
        }
    }

    private fun failed(item: Item, temp: File, error: Exception, result: SaveResult = SaveResult.Failed): SaveResult {
        temp.delete()
        logger.warn(TAG, "Save failed for item id=${item.id}: ${error::class.simpleName}")
        return result
    }

    private companion object {
        const val TAG = "Save"
    }
}
