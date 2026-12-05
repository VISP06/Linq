package com.vishruth.linq.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.MimeTypes
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.isRiskyForOpen
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Open on the phone: `ACTION_VIEW` with the file's FileProvider URI, its stored MIME type (or the one for its
 * extension when the type is unknown) and a read grant. When several apps can open it and none is the default,
 * Android shows its own "Open with" picker. Types that can run code (including APKs) are refused here too.
 */
class AndroidFileOpener(
    context: Context,
    private val files: StoredFiles,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : FileOpener {
    private val appContext = context.applicationContext

    override suspend fun open(item: Item): OpenResult {
        val name = item.fileName ?: return OpenResult.Failed
        if (isRiskyForOpen(name)) return OpenResult.Blocked
        val path = item.localPath ?: return OpenResult.Failed
        val uri = withContext(dispatcher) { files.contentUriFor(path) } ?: return OpenResult.Failed
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, viewType(name, item.mimeType))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(appContext.packageManager) == null) return OpenResult.NoApp
        return try {
            appContext.startActivity(intent)
            logger.info(TAG, "Opened item id=${item.id}")
            OpenResult.Opened
        } catch (_: ActivityNotFoundException) {
            OpenResult.NoApp
        } catch (e: SecurityException) {
            logger.warn(TAG, "Open failed for item id=${item.id}: ${e::class.simpleName}")
            OpenResult.Failed
        }
    }

    private fun viewType(name: String, mimeType: String?): String {
        val stored = MimeTypes.normalize(mimeType)
        if (stored != MimeTypes.OCTET_STREAM) return stored
        val extension = name.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: MimeTypes.OCTET_STREAM
    }

    private companion object {
        const val TAG = "Open"
    }
}
