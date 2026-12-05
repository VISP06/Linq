package com.vishruth.linq.platform

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.FileNameSanitizer
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.isRiskyForOpen
import java.awt.Desktop
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream

/**
 * Open on the desktop. The stored file is never opened itself: it is copied to `<openRoot>/<itemId>/<file name>`
 * (so the app shows the real name and an editor cannot change Linq's copy), and that copy is opened on
 * [dispatcher]. Types that can run code ([isRiskyForOpen]) are refused here too, not only hidden in the UI.
 * As an [AppService] it empties [openRoot] on start and on quit.
 */
class DesktopFileOpener(
    private val fileStore: FileStore,
    private val openRoot: File,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val launcher: DefaultAppLauncher = DefaultAppLauncher { Desktop.getDesktop().open(it) },
    private val canLaunch: () -> Boolean = { Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN) },
) : FileOpener, AppService {
    override suspend fun open(item: Item): OpenResult = withContext(dispatcher) {
        val name = item.fileName ?: return@withContext OpenResult.Failed
        if (isRiskyForOpen(name)) {
            logger.info(TAG, "Refused to open item id=${item.id}: risky type")
            return@withContext OpenResult.Blocked
        }
        val path = item.localPath ?: return@withContext OpenResult.Failed
        if (!canLaunch()) return@withContext OpenResult.NoApp
        val copy = copyForOpening(item.id, name, path) ?: return@withContext OpenResult.Failed
        try {
            launcher.open(copy)
            logger.info(TAG, "Opened item id=${item.id}")
            OpenResult.Opened
        } catch (e: IOException) {
            logger.warn(TAG, "No app opened item id=${item.id}: ${e::class.simpleName}")
            OpenResult.NoApp
        } catch (e: SecurityException) {
            logger.warn(TAG, "Open failed for item id=${item.id}: ${e::class.simpleName}")
            OpenResult.Failed
        } catch (e: UnsupportedOperationException) {
            logger.warn(TAG, "Open failed for item id=${item.id}: ${e::class.simpleName}")
            OpenResult.NoApp
        }
    }

    private suspend fun copyForOpening(itemId: String, name: String, path: String): File? {
        val folder = File(openRoot, FileNameSanitizer.sanitize(itemId))
        val target = File(folder, FileNameSanitizer.sanitize(name))
        val source = (fileStore.open(path) as? AppResult.Success)?.value ?: return null
        return try {
            folder.mkdirs()
            source.use { input -> target.outputStream().use { output -> input.asInputStream().copyTo(output) } }
            target
        } catch (e: IOException) {
            // The previous copy may still be open (and locked) in another app; open that one.
            logger.warn(TAG, "Could not refresh the copy of item id=$itemId: ${e::class.simpleName}")
            target.takeIf { it.isFile }
        }
    }

    override suspend fun start() {
        withContext(dispatcher) { clean() }
    }

    override fun stop() {
        clean()
    }

    /** Deletes the copies; files still open in other apps may stay until the next start. */
    private fun clean() {
        if (openRoot.exists() && !openRoot.deleteRecursively()) logger.info(TAG, "Some opened copies are still in use")
    }

    companion object {
        private const val TAG = "Open"

        /** `%TEMP%\Linq-open`. */
        fun defaultOpenRoot(): File = File(System.getProperty("java.io.tmpdir"), "Linq-open")
    }
}
