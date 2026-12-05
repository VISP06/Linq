package com.vishruth.linq.data

import com.vishruth.linq.core.AppResult
import kotlinx.io.IOException
import kotlinx.io.Source

/** Result of a successful [FileStore.save]. [relativePath] uses `/` separators and is relative to the store root. */
data class StoredFile(val relativePath: String, val sizeBytes: Long)

/** One item folder of the store. [lastModifiedMillis] is null when the platform cannot tell. */
data class StoredFolder(val id: String, val lastModifiedMillis: Long?)

/** Thrown (wrapped in [AppResult.Failure.error]) when a stream exceeds the size cap. */
class FileTooLargeException(val limitBytes: Long) : IOException("File exceeds the limit of $limitBytes bytes")

/**
 * Writes one file chunk by chunk (for network streams). The data goes to a temp file; [commit] moves it into
 * place atomically, [abort] deletes it. [write] throws [FileTooLargeException] once the limit is passed (the temp
 * file is then already deleted).
 */
interface FileWriter {
    val bytesWritten: Long

    suspend fun write(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size)

    suspend fun commit(): AppResult<StoredFile>

    suspend fun abort()
}

/**
 * Local storage for item files. All paths are relative to a fixed root and validated against traversal.
 * Thumbnails are cached next to the file as `<id>/<id>.thumb.jpg` and deleted with it.
 */
interface FileStore {
    /**
     * Streams [source] into the store as `<id>/<sanitized fileName>`. The write is atomic and is aborted
     * and cleaned up when the size cap is exceeded. The caller keeps ownership of [source] and must close it.
     */
    suspend fun save(id: String, fileName: String, mimeType: String?, source: Source): AppResult<StoredFile>

    /** Starts writing `<id>/<sanitized fileName>` chunk by chunk, with at most [maxBytes] bytes. */
    suspend fun openWriter(id: String, fileName: String, mimeType: String?, maxBytes: Long): AppResult<FileWriter>

    /** Opens the stored file for reading. The caller must close the returned source. */
    suspend fun open(path: String): AppResult<Source>

    /** Deletes the file and its cached thumbnail. Returns true when a file was removed. */
    suspend fun delete(path: String): AppResult<Boolean>

    /** Size in bytes, or null when the file does not exist or the path is invalid. */
    suspend fun sizeOf(path: String): Long?

    /** Total size of all stored files in bytes. */
    suspend fun totalSize(): Long

    /**
     * JPEG bytes of the cached thumbnail (at most [DEFAULT_THUMBNAIL_PX] px, white behind transparency), created on
     * first use. Null when the file is missing or not a readable image.
     */
    suspend fun thumbnailFor(path: String): ByteArray?

    /** JPEG bytes of the image scaled down to at most [maxPx] (not cached), for a full-screen preview. */
    suspend fun previewFor(path: String, maxPx: Int = PREVIEW_PX): ByteArray?

    /** Format and size of a stored image, read from its header only. Null when it is not a supported image. */
    suspend fun imageInfo(path: String): ImageInfo?

    /**
     * True when the store's volume has room for [sizeBytes] plus [SPACE_MARGIN_BYTES], checked before a download
     * starts. True when the free space cannot be determined.
     */
    suspend fun hasSpaceFor(sizeBytes: Long): Boolean

    /** The item folders in the store (`<id>/`) with their last change time, for the orphan sweep. */
    suspend fun storedIds(): List<StoredFolder>

    /** Deletes the folder of [id] with everything in it. */
    suspend fun deleteStored(id: String)

    /** Deletes temp files (unfinished writes after a crash) last changed before [cutoffMillis]. Returns how many. */
    suspend fun sweepTemp(cutoffMillis: Long): Int

    /** Deletes every stored file and thumbnail. */
    suspend fun clear()

    companion object {
        const val DEFAULT_THUMBNAIL_PX = 512
        const val PREVIEW_PX = 2048
        const val SPACE_MARGIN_BYTES = 50L * 1024 * 1024
    }
}
