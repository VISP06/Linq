package com.vishruth.linq.data

import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import kotlinx.io.Buffer
import kotlinx.io.Source
import kotlinx.io.readByteArray

/** In-memory [FileStore] for tests. Set [failSaves] to make every save fail, [freeBytes] to simulate a full disk. */
class FakeFileStore : FileStore {
    val files = mutableMapOf<String, ByteArray>()
    val deleted = mutableListOf<String>()
    var failSaves = false
    var freeBytes: Long? = null

    override suspend fun save(id: String, fileName: String, mimeType: String?, source: Source): AppResult<StoredFile> {
        if (failSaves) return AppResult.Failure(AppError("save failed"))
        val bytes = source.readByteArray()
        val path = "$id/$fileName"
        files[path] = bytes
        return AppResult.Success(StoredFile(path, bytes.size.toLong()))
    }

    override suspend fun openWriter(id: String, fileName: String, mimeType: String?, maxBytes: Long): AppResult<FileWriter> {
        if (failSaves) return AppResult.Failure(AppError("save failed"))
        val path = "$id/$fileName"
        return AppResult.Success(
            object : FileWriter {
                private val buffer = Buffer()
                override var bytesWritten: Long = 0

                override suspend fun write(bytes: ByteArray, offset: Int, length: Int) {
                    if (bytesWritten + length > maxBytes) throw FileTooLargeException(maxBytes)
                    buffer.write(bytes, offset, offset + length)
                    bytesWritten += length
                }

                override suspend fun commit(): AppResult<StoredFile> {
                    files[path] = buffer.readByteArray()
                    return AppResult.Success(StoredFile(path, bytesWritten))
                }

                override suspend fun abort() = Unit
            },
        )
    }

    override suspend fun open(path: String): AppResult<Source> {
        val bytes = files[path] ?: return AppResult.Failure(AppError("missing"))
        return AppResult.Success(Buffer().apply { write(bytes) })
    }

    override suspend fun delete(path: String): AppResult<Boolean> {
        deleted += path
        return AppResult.Success(files.remove(path) != null)
    }

    override suspend fun sizeOf(path: String): Long? = files[path]?.size?.toLong()

    override suspend fun totalSize(): Long = files.values.sumOf { it.size.toLong() }

    override suspend fun thumbnailFor(path: String): ByteArray? = null

    override suspend fun previewFor(path: String, maxPx: Int): ByteArray? = null

    override suspend fun hasSpaceFor(sizeBytes: Long): Boolean =
        freeBytes?.let { it >= sizeBytes + FileStore.SPACE_MARGIN_BYTES } ?: true

    /** Last change time per folder id for [storedIds]; folders without an entry report null. */
    val folderTimes = mutableMapOf<String, Long>()
    var tempFiles = 0

    override suspend fun storedIds(): List<StoredFolder> =
        files.keys.map { it.substringBefore('/') }.distinct().map { StoredFolder(it, folderTimes[it]) }

    override suspend fun deleteStored(id: String) {
        files.keys.filter { it.startsWith("$id/") }.forEach { deleted += it; files.remove(it) }
    }

    override suspend fun sweepTemp(cutoffMillis: Long): Int = tempFiles.also { tempFiles = 0 }

    override suspend fun clear() {
        files.clear()
    }

    override suspend fun imageInfo(path: String): ImageInfo? =
        files[path]?.let { bytes -> ImageHeader.read(Buffer().apply { write(bytes) }) }
}
