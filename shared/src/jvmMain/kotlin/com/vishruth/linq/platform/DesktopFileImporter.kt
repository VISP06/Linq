package com.vishruth.linq.platform

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.FileNameSanitizer
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.FileTooLargeException
import com.vishruth.linq.data.FileWriter
import com.vishruth.linq.data.ImageHeader
import com.vishruth.linq.data.ImageInfo
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.MimeTypes
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.client.TransferDirection
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.platform.clipboard.ClipboardImages
import com.vishruth.linq.platform.clipboard.ClipboardRead
import com.vishruth.linq.platform.share.classifyShared
import com.vishruth.linq.ui.Strings
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URLConnection
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.asSource
import kotlinx.io.buffered

/**
 * Adds local files on the desktop: the Add files button, drag and drop and Ctrl+V all end in [importFiles].
 *
 * Folders, empty files and files over 25 MB are skipped with a notice naming the file. Every other file becomes
 * one item right away (PENDING, bytes MISSING, so its card shows the progress from [tracker]); the bytes are
 * streamed into the [fileStore], and only then the item is marked READY, which gives it its `syncSeq` and sends it
 * to the phone. Previewable images (PNG, JPEG, WebP, GIF, BMP, at most 100 MP) become IMAGE items, everything else
 * FILE ([classifyShared]). All work runs on [ioDispatcher]; the public entry points return at once.
 */
class DesktopFileImporter(
    private val fileStore: FileStore,
    private val repository: ItemRepository,
    private val tracker: TransferTracker,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val picker: FilesPicker,
    private val paste: PasteSource,
    private val alreadyCaptured: (pixelHash: String) -> Boolean = { false },
    private val maxBytes: Long = Constants.MAX_FILE_BYTES,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val newId: () -> String = { Uuid.random().toString() },
) : FileImporter {
    private val mutableNotices = MutableSharedFlow<String>(extraBufferCapacity = NOTICE_BUFFER)
    override val notices: SharedFlow<String> = mutableNotices.asSharedFlow()

    override fun pickFiles() {
        scope.launch(ioDispatcher) { importFiles(picker.pick()) }
    }

    override fun importPaths(paths: List<String>) {
        scope.launch(ioDispatcher) { importFiles(paths.map(::File)) }
    }

    /**
     * Ctrl+V inside the window: files on the clipboard are imported, a picture too unless text is also there (the
     * text field pastes the text) or the clipboard watcher already captured it. Returns true when Linq handles the
     * key; the reading and copying happen in the background.
     */
    fun pasteFromClipboard(): Boolean {
        val kind = paste.kind()
        if (kind == PasteKind.OTHER) return false
        scope.launch(ioDispatcher) {
            when (val content = paste.read()) {
                is PasteContent.Files -> importFiles(content.files)
                is PasteContent.Picture -> importPicture(content.image)
                PasteContent.Other -> Unit
            }
        }
        return true
    }

    /** Imports [files] in order. Returns the ids of the items it created. */
    suspend fun importFiles(files: List<File>): List<String> = withContext(ioDispatcher) {
        if (files.any { it.isDirectory }) notice(Strings.FOLDERS_NOT_SUPPORTED)
        val now = clock.nowMillis()
        files.filterNot { it.isDirectory }.mapIndexedNotNull { index, file -> importFile(file, now + index) }
    }

    private suspend fun importFile(file: File, createdAt: Long): String? {
        val displayName = file.name
        if (!file.isFile || !file.canRead()) return skip(Strings.fileUnreadable(displayName))
        val size = file.length()
        if (size == 0L) return skip(Strings.fileEmpty(displayName))
        if (size > maxBytes) return skip(Strings.fileTooLarge(displayName))
        val name = FileNameSanitizer.sanitize(displayName)
        val image = try {
            imageInfoOf(file)
        } catch (e: IOException) {
            logger.warn(TAG, "Could not read a dropped file: ${e::class.simpleName}")
            return skip(Strings.fileUnreadable(displayName))
        }
        val type = if (image != null) ItemType.IMAGE else ItemType.FILE
        val mimeType = image?.format?.mimeType ?: MimeTypes.normalize(probeMimeType(file))
        return import(name, type, mimeType, size, createdAt, displayName) { file.inputStream() }
    }

    /** A pasted picture (not a file): encoded as PNG like a captured screenshot. */
    private suspend fun importPicture(picture: java.awt.Image) {
        when (val encoded = ClipboardImages.encode(picture)) {
            is ClipboardRead.Image -> {
                if (alreadyCaptured(encoded.pixelHash)) return
                val name = Strings.pastedImageName(nameTime.format(Instant.ofEpochMilli(clock.nowMillis()).atZone(zone)))
                val size = encoded.png.size.toLong()
                import(name, ItemType.IMAGE, PNG_MIME, size, clock.nowMillis(), name) { ByteArrayInputStream(encoded.png) }
            }
            is ClipboardRead.ImageTooLarge -> notice(Strings.fileTooLarge(Strings.IMAGE_FALLBACK_NAME))
            else -> Unit
        }
    }

    /** Creates the PENDING item, streams the bytes in, then marks it READY (numbered and sent). */
    private suspend fun import(
        name: String,
        type: ItemType,
        mimeType: String,
        size: Long,
        createdAt: Long,
        displayName: String,
        open: () -> InputStream,
    ): String? {
        val id = newId()
        val item = Item(
            id = id,
            createdAt = createdAt,
            source = DeviceSource.LAPTOP,
            type = type,
            fileName = name,
            mimeType = mimeType,
            sizeBytes = size,
            syncStatus = SyncStatus.PENDING,
            fileStatus = FileStatus.MISSING,
        )
        if (!insert(item)) return skip(Strings.fileUnreadable(displayName))
        tracker.start(id, TransferDirection.IMPORT, size)
        try {
            val writer = (fileStore.openWriter(id, name, mimeType, maxBytes) as? AppResult.Success)?.value
                ?: return fail(id, Strings.fileUnreadable(displayName))
            when (copy(open, writer, id)) {
                CopyResult.DONE -> Unit
                CopyResult.TOO_LARGE -> return fail(id, Strings.fileTooLarge(displayName))
                CopyResult.FAILED -> return fail(id, Strings.fileUnreadable(displayName))
            }
            val stored = (writer.commit() as? AppResult.Success)?.value ?: return fail(id, Strings.fileUnreadable(displayName))
            if (type == ItemType.IMAGE) fileStore.thumbnailFor(stored.relativePath)
            if (repository.markFileReady(id, stored.relativePath, stored.sizeBytes, mimeType) == null) {
                // Deleted while it was being copied.
                fileStore.delete(stored.relativePath)
                return null
            }
            repository.markSynced(id)
            logger.info(TAG, "Imported item id=$id type=$type size=${stored.sizeBytes}")
            return id
        } finally {
            tracker.finish(id)
        }
    }

    private suspend fun copy(open: () -> InputStream, writer: FileWriter, id: String): CopyResult {
        val buffer = ByteArray(CHUNK_BYTES)
        return try {
            open().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    if (read > 0) {
                        writer.write(buffer, 0, read)
                        tracker.progress(id, writer.bytesWritten)
                    }
                }
            }
            CopyResult.DONE
        } catch (e: CancellationException) {
            writer.abort()
            throw e
        } catch (_: FileTooLargeException) {
            writer.abort()
            CopyResult.TOO_LARGE
        } catch (e: IOException) {
            writer.abort()
            logger.warn(TAG, "Copy failed for item id=$id: ${e::class.simpleName}")
            CopyResult.FAILED
        }
    }

    private suspend fun insert(item: Item): Boolean = try {
        repository.insert(item)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.warn(TAG, "Could not save item id=${item.id}: ${e::class.simpleName}")
        false
    }

    /** Removes the unfinished item (and its card) and tells the user why. */
    private suspend fun fail(id: String, message: String): String? {
        repository.delete(id)
        return skip(message)
    }

    private fun skip(message: String): String? {
        notice(message)
        return null
    }

    private fun notice(message: String) {
        mutableNotices.tryEmit(message)
    }

    /** The header of a previewable image (at most 100 MP), or null when the file is not one. Reads the header only. */
    private fun imageInfoOf(file: File): ImageInfo? {
        val head = file.inputStream().use { it.readNBytes(HEAD_BYTES) }
        if (classifyShared(null, file.name, head) != ItemType.IMAGE) return null
        val info = file.inputStream().asSource().buffered().use { ImageHeader.read(it) } ?: return null
        return info.takeIf { it.pixels <= ImageHeader.MAX_PIXELS }
    }

    private fun probeMimeType(file: File): String? =
        runCatching { Files.probeContentType(file.toPath()) }.getOrNull() ?: URLConnection.guessContentTypeFromName(file.name)

    private enum class CopyResult { DONE, TOO_LARGE, FAILED }

    private companion object {
        const val TAG = "Import"
        const val PNG_MIME = "image/png"
        const val HEAD_BYTES = 32
        const val CHUNK_BYTES = 64 * 1024
        const val NOTICE_BUFFER = 16
        val nameTime: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss")
    }
}
