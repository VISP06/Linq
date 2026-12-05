package com.vishruth.linq.platform.share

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
import com.vishruth.linq.data.ImageFormat
import com.vishruth.linq.data.ImageHeader
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.Source

/**
 * One shared image, already opened. [source] is null when the content could not be opened (no permission, gone);
 * the importer closes it.
 */
class SharedImageInput(val displayName: String?, val source: Source?)

/** How many shared images were saved, and why the others were not. */
data class ImportSummary(val saved: Int = 0, val tooLarge: Int = 0, val notAnImage: Int = 0, val failed: Int = 0)

/**
 * Copies shared images into the [FileStore] chunk by chunk (never fully in memory, capped at 25 MB) and saves
 * each one as a PENDING IMAGE item, so the sync engine sends it. The format and MIME type come from the file's
 * bytes, the name from [SharedImageInput.displayName] (sanitized, "image" when missing).
 */
class SharedImageImporter(
    private val fileStore: FileStore,
    private val repository: ItemRepository,
    private val clock: Clock,
    private val source: DeviceSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val maxBytes: Long = Constants.MAX_FILE_BYTES,
    private val newId: () -> String = { Uuid.random().toString() },
) {
    suspend fun import(images: List<SharedImageInput>): ImportSummary = withContext(ioDispatcher) {
        val now = clock.nowMillis()
        var summary = ImportSummary()
        images.forEachIndexed { index, input ->
            val outcome = input.source?.use { importOne(it, input.displayName, now + index) } ?: Outcome.FAILED
            summary = when (outcome) {
                Outcome.SAVED -> summary.copy(saved = summary.saved + 1)
                Outcome.TOO_LARGE -> summary.copy(tooLarge = summary.tooLarge + 1)
                Outcome.NOT_AN_IMAGE -> summary.copy(notAnImage = summary.notAnImage + 1)
                Outcome.FAILED -> summary.copy(failed = summary.failed + 1)
            }
        }
        logger.info(TAG, "Shared images: $summary")
        summary
    }

    private suspend fun importOne(source: Source, displayName: String?, createdAt: Long): Outcome {
        val format = try {
            ImageHeader.sniff(source.peekHead())
        } catch (e: IOException) {
            logger.warn(TAG, "Could not read a shared image: ${e::class.simpleName}")
            return Outcome.FAILED
        } ?: return Outcome.NOT_AN_IMAGE
        val id = newId()
        val name = FileNameSanitizer.sanitize(displayName?.takeIf { it.isNotBlank() } ?: DEFAULT_NAME, format.mimeType)
        val writer = (fileStore.openWriter(id, name, format.mimeType, maxBytes) as? AppResult.Success)?.value
            ?: return Outcome.FAILED
        val outcome = copy(source, writer)
        if (outcome != Outcome.SAVED) return outcome
        val stored = (writer.commit() as? AppResult.Success)?.value ?: return Outcome.FAILED
        return if (insert(id, createdAt, name, format, stored.relativePath, stored.sizeBytes)) {
            Outcome.SAVED
        } else {
            fileStore.delete(stored.relativePath)
            Outcome.FAILED
        }
    }

    private suspend fun copy(source: Source, writer: FileWriter): Outcome {
        val buffer = ByteArray(CHUNK_BYTES)
        return try {
            while (true) {
                val read = source.readAtMostTo(buffer)
                if (read == -1) break
                if (read > 0) writer.write(buffer, 0, read)
            }
            Outcome.SAVED
        } catch (e: CancellationException) {
            writer.abort()
            throw e
        } catch (_: FileTooLargeException) {
            writer.abort()
            Outcome.TOO_LARGE
        } catch (e: IOException) {
            writer.abort()
            logger.warn(TAG, "Could not copy a shared image: ${e::class.simpleName}")
            Outcome.FAILED
        }
    }

    private suspend fun insert(id: String, createdAt: Long, name: String, format: ImageFormat, path: String, size: Long): Boolean {
        val item = Item(
            id = id,
            createdAt = createdAt,
            source = source,
            type = ItemType.IMAGE,
            fileName = name,
            mimeType = format.mimeType,
            sizeBytes = size,
            localPath = path,
            syncStatus = SyncStatus.PENDING,
            fileStatus = FileStatus.READY,
        )
        return try {
            repository.insert(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn(TAG, "Could not save shared image id=$id: ${e::class.simpleName}")
            false
        }
    }

    /** The first bytes of [this], without consuming them. */
    private fun Source.peekHead(): ByteArray {
        val head = ByteArray(HEAD_BYTES)
        var filled = 0
        peek().use { peeked ->
            while (filled < HEAD_BYTES) {
                val read = peeked.readAtMostTo(head, filled, HEAD_BYTES)
                if (read == -1) break
                filled += read
            }
        }
        return head.copyOf(filled)
    }

    private enum class Outcome { SAVED, TOO_LARGE, NOT_AN_IMAGE, FAILED }

    private companion object {
        const val TAG = "Share"
        const val DEFAULT_NAME = "image"
        const val HEAD_BYTES = 32
        const val CHUNK_BYTES = 64 * 1024
    }
}
