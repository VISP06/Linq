package com.vishruth.linq.platform

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.ui.Strings
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream

/**
 * Save on the phone: copies a stored image into `Pictures/Linq`, streamed, keeping its MIME type and extension.
 * Android 10+ goes through MediaStore (`IS_PENDING` while writing, no permission needed). Android 7 to 9 writes the
 * file directly after [permission] is granted and then asks the media scanner to index it.
 */
class AndroidFileSaver(
    context: Context,
    private val fileStore: FileStore,
    private val permission: StoragePermission,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : FileSaver {
    private val appContext = context.applicationContext

    override suspend fun save(item: Item): SaveResult {
        val path = item.localPath
        if (item.type != ItemType.IMAGE || path == null) return SaveResult.Failed
        val target = SaveNames.forImage(item.fileName, item.mimeType)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !permission.ensureGranted()) return SaveResult.PermissionDenied
        return withContext(dispatcher) {
            val saved = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveToMediaStore(path, target) else saveToPictures(path, target)
            } catch (e: IOException) {
                logger.warn(TAG, "Save failed for item id=${item.id}: ${e::class.simpleName}")
                false
            } catch (e: SecurityException) {
                logger.warn(TAG, "Save failed for item id=${item.id}: ${e::class.simpleName}")
                false
            }
            if (saved) logger.info(TAG, "Saved item id=${item.id}")
            if (saved) SaveResult.Saved(Strings.PICTURES_LINQ) else SaveResult.Failed
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun saveToMediaStore(path: String, target: SaveTarget): Boolean {
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, target.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, target.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: return false
        val copied = try {
            resolver.openOutputStream(uri)?.use { copyStored(path, it) } ?: false
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
        if (!copied) {
            resolver.delete(uri, null, null)
            return false
        }
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return true
    }

    /** Android 7 to 9: writes `<shared storage>/Pictures/Linq/<name>` (a temp file, then renamed) and indexes it. */
    private suspend fun saveToPictures(path: String, target: SaveTarget): Boolean {
        val appPictures = appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return false
        val root = SaveNames.sharedStorageRoot(appPictures.absolutePath) ?: return false
        val folder = File(File(root, Environment.DIRECTORY_PICTURES), FOLDER)
        if (!folder.isDirectory && !folder.mkdirs()) return false
        val name = SaveNames.uniqueName(target.displayName) { File(folder, it).exists() }
        val file = File(folder, name)
        val temp = File(folder, ".$name.linq-part")
        val copied = try {
            temp.outputStream().use { copyStored(path, it) }
        } catch (e: IOException) {
            temp.delete()
            throw e
        }
        if (!copied || !temp.renameTo(file)) {
            temp.delete()
            return false
        }
        MediaScannerConnection.scanFile(appContext, arrayOf(file.absolutePath), arrayOf(target.mimeType), null)
        return true
    }

    private suspend fun copyStored(path: String, output: OutputStream): Boolean {
        val source = (fileStore.open(path) as? AppResult.Success)?.value ?: return false
        source.use { it.asInputStream().copyTo(output) }
        return true
    }

    private companion object {
        const val TAG = "Save"
        const val FOLDER = "Linq"
    }
}
