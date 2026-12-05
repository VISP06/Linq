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
import com.vishruth.linq.data.ImageHeader
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.MimeTypes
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
 * One shared stream, already opened. [source] is null when the content could not be opened (no permission, gone);
 * the importer closes it. [mimeType] is what the content resolver (or the extension) said.
 */
class SharedFileInput(val displayName: String?, val mimeType: String?, val source: Source?)

/** How many shared streams were saved, and why the others were not ([tooLargeNames] for the message). */
data class ImportSummary(
    val saved: Int = 0,
    val tooLarge: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val tooLargeNames: List<String> = emptyList(),
)

/**
 * Copies shared images and files into the [FileStore] chunk by chunk (never fully in memory, capped at 25 MB) and
 * saves each one as a PENDING item, so the sync engine sends it. The first bytes decide the type
 * ([classifyShared]): previewable images (PNG, JPEG, WebP, GIF, BMP, at most 100 MP) become IMAGE with the sniffed
 * MIME type, everything else (HEIC, PDF, ...) FILE with the normalized reported type. Empty streams are skipped.
 */
class SharedFileImporter(
    private val fileStore: FileStore,
    private val repository: ItemRepository,
    private val clock: Clock,
    private val localSource: DeviceSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val maxBytes: Long = Constants.MAX_FILE_BYTES,
    private val newId: () -> String = { Uuid.random().toString() },
) {
    suspend fun import(inputs: List<SharedFileInput>): ImportSummary = withContext(ioDispatcher) {
        val now = clock.nowMillis()
        var summary = ImportSummary()
        inputs.forEachIndexed { index, input ->
            val outcome = input.source?.use { importOne(it, input, now + index) } ?: Outcome.FAILED
            summary = when (outcome) {
                Outcome.SAVED -> summary.copy(saved = summary.saved + 1)
                Outcome.TOO_LARGE -> summary.copy(
                    tooLarge = summary.tooLarge + 1,
                    tooLargeNames = summary.tooLargeNames + (input.displayName ?: FileNameSanitizer.FALLBACK_NAME),
                )
                Outcome.EMPTY -> summary.copy(empty = summary.empty + 1)
                Outcome.FAILED -> summary.copy(failed = summary.failed + 1)
            }
        }
        logger.info(TAG, "Shared streams: $summary")
        summary
    }

    private suspend fun importOne(source: Source, input: SharedFileInput, createdAt: Long): Outcome {
        val head = try {
            source.peekHead()
        } catch (e: IOException) {
            logger.warn(TAG, "Could not read a shared stream: ${e::class.simpleName}")
            return Outcome.FAILED
        }
        if (head.isEmpty()) return Outcome.EMPTY
        val sniffed = ImageHeader.sniff(head)
        val looksLikeImage = classifyShared(input.mimeType, input.displayName, head) == ItemType.IMAGE && sniffed != null
        val fileMime = MimeTypes.normalize(input.mimeType)
        val mimeType = if (looksLikeImage) requireNotNull(sniffed).mimeType else fileMime
        val fallback = if (looksLikeImage) DEFAULT_IMAGE_NAME else FileNameSanitizer.FALLBACK_NAME
        val name = FileNameSanitizer.sanitize(input.displayName?.takeIf { it.isNotBlank() } ?: fallback, mimeType)
        val id = newId()
        val writer = (fileStore.openWriter(id, name, mimeType, maxBytes) as? AppResult.Success)?.value ?: return Outcome.FAILED
        val copied = copy(source, writer)
        if (copied != Outcome.SAVED) return copied
        val stored = (writer.commit() as? AppResult.Success)?.value ?: return Outcome.FAILED
        // A huge or broken image header cannot be previewed: send it as a plain file instead.
        val info = if (looksLikeImage) fileStore.imageInfo(stored.relativePath) else null
        val isImage = info != null && info.pixels <= ImageHeader.MAX_PIXELS
        val item = Item(
            id = id,
            createdAt = createdAt,
            source = localSource,
            type = if (isImage) ItemType.IMAGE else ItemType.FILE,
            fileName = name,
            mimeType = mimeType,
            sizeBytes = stored.sizeBytes,
            localPath = stored.relativePath,
            syncStatus = SyncStatus.PENDING,
            fileStatus = FileStatus.READY,
        )
        return if (insert(item)) {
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
            logger.warn(TAG, "Could not copy a shared stream: ${e::class.simpleName}")
            Outcome.FAILED
        }
    }

    private suspend fun insert(item: Item): Boolean = try {
        repository.insert(item)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.warn(TAG, "Could not save shared item id=${item.id}: ${e::class.simpleName}")
        false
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

    private enum class Outcome { SAVED, TOO_LARGE, EMPTY, FAILED }

    private companion object {
        const val TAG = "Share"
        const val DEFAULT_IMAGE_NAME = "image"
        const val HEAD_BYTES = 32
        const val CHUNK_BYTES = 64 * 1024
    }
}
