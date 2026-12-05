package com.vishruth.linq.data

import com.vishruth.linq.core.AppResult
import kotlinx.io.IOException
import kotlinx.io.Source

/** Result of a successful [FileStore.save]. [relativePath] uses `/` separators and is relative to the store root. */
data class StoredFile(val relativePath: String, val sizeBytes: Long)

/** Thrown (wrapped in [AppResult.Failure.error]) when a stream exceeds the size cap. */
class FileTooLargeException(val limitBytes: Long) : IOException("File exceeds the limit of $limitBytes bytes")

/** Local storage for item files. All paths are relative to a fixed root and validated against traversal. */
interface FileStore {
    /**
     * Streams [source] into the store as `<id>/<sanitized fileName>`. The write is atomic and is aborted
     * and cleaned up when the size cap is exceeded. The caller keeps ownership of [source] and must close it.
     */
    suspend fun save(id: String, fileName: String, mimeType: String?, source: Source): AppResult<StoredFile>

    /** Opens the stored file for reading. The caller must close the returned source. */
    suspend fun open(path: String): AppResult<Source>

    /** Deletes the file. Returns true when a file was removed. */
    suspend fun delete(path: String): AppResult<Boolean>

    /** Size in bytes, or null when the file does not exist or the path is invalid. */
    suspend fun sizeOf(path: String): Long?

    /** Total size of all stored files in bytes. */
    suspend fun totalSize(): Long

    /** PNG bytes of a thumbnail that fits in [maxPx] x [maxPx], or null when the file is not a readable image. */
    suspend fun thumbnailFor(path: String, maxPx: Int = DEFAULT_THUMBNAIL_PX): ByteArray?

    companion object {
        const val DEFAULT_THUMBNAIL_PX = 512
    }
}
