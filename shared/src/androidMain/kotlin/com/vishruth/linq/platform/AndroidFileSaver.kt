package com.vishruth.linq.platform

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.usableSpaceBytes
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
 * Save on the phone, streamed: images go to `Pictures/Linq`, files to `Download/Linq`, keeping the MIME type.
 * Android 10+ goes through MediaStore (`IS_PENDING` while writing, no permission needed; MediaStore picks a unique
 * name). Android 7 to 9 writes the file directly after [permission] is granted (adding " (1)" on a name clash) and
 * then asks the media scanner to index it. Shared storage must have room for the file plus 50 MB.
 */
class AndroidFileSaver(
    context: Context,
    private val fileStore: FileStore,
    private val permission: StoragePermission,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : FileSaver {
    private val appContext = context.applicationContext

    private class Destination(val folder: String, val label: String)

    override suspend fun save(item: Item): SaveResult {
        val path = item.localPath ?: return SaveResult.Failed
        val target = when (item.type) {
            ItemType.IMAGE -> SaveNames.forImage(item.fileName, item.mimeType)
            ItemType.FILE -> SaveNames.forFile(item.fileName, item.mimeType)
            ItemType.TEXT, ItemType.LINK -> return SaveResult.Failed
        }
        val destination = if (item.type == ItemType.IMAGE) {
            Destination(Environment.DIRECTORY_PICTURES, Strings.PICTURES_LINQ)
        } else {
            Destination(Environment.DIRECTORY_DOWNLOADS, Strings.DOWNLOADS_LINQ)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !permission.ensureGranted()) return SaveResult.PermissionDenied
        return withContext(dispatcher) {
            val size = item.sizeBytes ?: fileStore.sizeOf(path) ?: return@withContext SaveResult.Failed
            if (!hasSharedSpaceFor(size)) return@withContext SaveResult.NoSpace
            val savedName = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveToMediaStore(path, target, item.type, destination.folder)
                } else {
                    saveToFolder(path, target, destination.folder)
                }
            } catch (e: IOException) {
                logger.warn(TAG, "Save failed for item id=${item.id}: ${e::class.simpleName}")
                null
            } catch (e: SecurityException) {
                logger.warn(TAG, "Save failed for item id=${item.id}: ${e::class.simpleName}")
                null
            }
            if (savedName == null) return@withContext SaveResult.Failed
            logger.info(TAG, "Saved item id=${item.id}")
            SaveResult.Saved(destination.label, savedName)
        }
    }

    /** Free space on the primary shared volume (the one that holds the app's external files folder). */
    private fun hasSharedSpaceFor(size: Long): Boolean {
        val probe = appContext.getExternalFilesDir(null) ?: return true
        val free = usableSpaceBytes(probe.absolutePath) ?: return true
        return free >= size + FileStore.SPACE_MARGIN_BYTES
    }

    /** Returns the name MediaStore gave the file, or null when it failed. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun saveToMediaStore(path: String, target: SaveTarget, type: ItemType, folder: String): String? {
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, target.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, target.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = if (type == ItemType.IMAGE) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val uri = resolver.insert(collection, values) ?: return null
        val copied = try {
            resolver.openOutputStream(uri)?.use { copyStored(path, it) } ?: false
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
        if (!copied) {
            resolver.delete(uri, null, null)
            return null
        }
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return displayNameOf(uri) ?: target.displayName
    }

    private fun displayNameOf(uri: Uri): String? =
        appContext.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    /** Android 7 to 9: writes `<shared storage>/<folder>/Linq/<name>` (a temp file, then renamed) and indexes it. */
    private suspend fun saveToFolder(path: String, target: SaveTarget, folder: String): String? {
        val appFiles = appContext.getExternalFilesDir(folder) ?: return null
        val root = SaveNames.sharedStorageRoot(appFiles.absolutePath) ?: return null
        val directory = File(File(root, folder), FOLDER)
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val name = SaveNames.uniqueName(target.displayName) { File(directory, it).exists() }
        val file = File(directory, name)
        val temp = File(directory, ".$name.linq-part")
        val copied = try {
            temp.outputStream().use { copyStored(path, it) }
        } catch (e: IOException) {
            temp.delete()
            throw e
        }
        if (!copied || !temp.renameTo(file)) {
            temp.delete()
            return null
        }
        MediaScannerConnection.scanFile(appContext, arrayOf(file.absolutePath), arrayOf(target.mimeType), null)
        return name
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
