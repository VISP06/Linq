package com.vishruth.linq.data

import com.vishruth.linq.core.AppDispatchers
import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.appResultOf
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/**
 * [FileStore] backed by the platform file system under [rootDir].
 * Files are written to a temp file first and then moved into place atomically. File content is always streamed;
 * only the small cached thumbnails are read into memory. [freeSpace] reports the usable bytes on the volume of a
 * path (null when unknown).
 */
class LocalFileStore(
    rootDir: String,
    private val dispatchers: AppDispatchers,
    private val maxFileBytes: Long = Constants.MAX_FILE_BYTES,
    private val freeSpace: (String) -> Long? = ::usableSpaceBytes,
) : FileStore {
    private val root = Path(rootDir)
    private val tempDir = Path(root, TEMP_DIR_NAME)
    private val fileSystem = SystemFileSystem

    override suspend fun save(
        id: String,
        fileName: String,
        mimeType: String?,
        source: Source,
    ): AppResult<StoredFile> {
        val writer = when (val opened = openWriter(id, fileName, mimeType, maxFileBytes)) {
            is AppResult.Success -> opened.value
            is AppResult.Failure -> return opened
        }
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        val copied = try {
            appResultOf {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = withContext(dispatchers.io) { source.readAtMostTo(buffer, 0, buffer.size) }
                    if (read == -1) break
                    writer.write(buffer, 0, read)
                }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { writer.abort() }
            throw e
        }
        return when (copied) {
            is AppResult.Success -> writer.commit()
            is AppResult.Failure -> {
                writer.abort()
                copied
            }
        }
    }

    override suspend fun openWriter(
        id: String,
        fileName: String,
        mimeType: String?,
        maxBytes: Long,
    ): AppResult<FileWriter> = withContext(dispatchers.io) {
        if (!StorePath.isValidId(id)) return@withContext AppResult.Failure(AppError("Invalid item id"))
        val safeName = FileNameSanitizer.sanitize(fileName, mimeType)
        val temp = Path(tempDir, "${Uuid.random()}.part")
        appResultOf {
            fileSystem.createDirectories(tempDir)
            LocalFileWriter(
                relativePath = "$id/$safeName",
                target = Path(root, id, safeName),
                temp = temp,
                sink = fileSystem.sink(temp).buffered(),
                limit = minOf(maxBytes, maxFileBytes),
            )
        }
    }

    override suspend fun open(path: String): AppResult<Source> = withContext(dispatchers.io) {
        val file = StorePath.resolveOrNull(root, path)
            ?: return@withContext AppResult.Failure(AppError("Invalid path"))
        appResultOf { fileSystem.source(file).buffered() }
    }

    override suspend fun delete(path: String): AppResult<Boolean> = withContext(dispatchers.io) {
        val file = StorePath.resolveOrNull(root, path)
            ?: return@withContext AppResult.Failure(AppError("Invalid path"))
        appResultOf {
            val existed = fileSystem.exists(file)
            fileSystem.delete(file, mustExist = false)
            thumbnailPathOf(path)?.let { fileSystem.delete(it, mustExist = false) }
            file.parent?.takeIf { it != root }?.let { removeIfEmpty(it) }
            existed
        }
    }

    override suspend fun sizeOf(path: String): Long? = withContext(dispatchers.io) {
        val file = StorePath.resolveOrNull(root, path) ?: return@withContext null
        fileSystem.metadataOrNull(file)?.takeIf { it.isRegularFile }?.size
    }

    override suspend fun totalSize(): Long = withContext(dispatchers.io) {
        if (!fileSystem.exists(root)) 0L else directorySize(root)
    }

    override suspend fun thumbnailFor(path: String): ByteArray? = withContext(dispatchers.io) {
        val file = StorePath.resolveOrNull(root, path) ?: return@withContext null
        val thumb = thumbnailPathOf(path) ?: return@withContext null
        if (!fileSystem.exists(file)) return@withContext null
        if (!fileSystem.exists(thumb)) {
            val bytes = createThumbnail(file.toString(), FileStore.DEFAULT_THUMBNAIL_PX) ?: return@withContext null
            val temp = Path(tempDir, "${Uuid.random()}.thumb")
            fileSystem.createDirectories(tempDir)
            fileSystem.sink(temp).buffered().use { it.write(bytes) }
            fileSystem.atomicMove(temp, thumb)
            return@withContext bytes
        }
        fileSystem.source(thumb).buffered().use { it.readByteArray() }
    }

    override suspend fun previewFor(path: String, maxPx: Int): ByteArray? = withContext(dispatchers.io) {
        val file = StorePath.resolveOrNull(root, path) ?: return@withContext null
        if (maxPx <= 0 || !fileSystem.exists(file)) return@withContext null
        createThumbnail(file.toString(), maxPx)
    }

    override suspend fun imageInfo(path: String): ImageInfo? = withContext(dispatchers.io) {
        val file = StorePath.resolveOrNull(root, path) ?: return@withContext null
        if (!fileSystem.exists(file)) return@withContext null
        fileSystem.source(file).buffered().use { ImageHeader.read(it) }
    }

    override suspend fun storedIds(): List<StoredFolder> = withContext(dispatchers.io) {
        if (!fileSystem.exists(root)) return@withContext emptyList()
        fileSystem.list(root)
            .filter { it != tempDir && fileSystem.metadataOrNull(it)?.isDirectory == true }
            .map { StoredFolder(it.name, lastModifiedMillis(it.toString())) }
    }

    override suspend fun deleteStored(id: String) = withContext(dispatchers.io) {
        if (!StorePath.isValidId(id)) return@withContext
        deleteRecursively(Path(root, id))
    }

    override suspend fun sweepTemp(cutoffMillis: Long): Int = withContext(dispatchers.io) {
        if (!fileSystem.exists(tempDir)) return@withContext 0
        val stale = fileSystem.list(tempDir).filter { (lastModifiedMillis(it.toString()) ?: Long.MAX_VALUE) < cutoffMillis }
        stale.forEach { fileSystem.delete(it, mustExist = false) }
        stale.size
    }

    override suspend fun clear() = withContext(dispatchers.io) {
        if (fileSystem.exists(root)) fileSystem.list(root).forEach { deleteRecursively(it) }
    }

    private fun deleteRecursively(path: Path) {
        if (fileSystem.metadataOrNull(path)?.isDirectory == true) fileSystem.list(path).forEach { deleteRecursively(it) }
        fileSystem.delete(path, mustExist = false)
    }

    override suspend fun hasSpaceFor(sizeBytes: Long): Boolean = withContext(dispatchers.io) {
        val free = freeSpace(root.toString()) ?: return@withContext true
        free >= sizeBytes + FileStore.SPACE_MARGIN_BYTES
    }

    /** `<id>/<id>.thumb.jpg` for a file stored at `<id>/<name>`, or null for an invalid path. */
    private fun thumbnailPathOf(path: String): Path? {
        val segments = StorePath.segmentsOrNull(path) ?: return null
        if (segments.size != 2) return null
        val id = segments.first()
        return Path(root, id, "$id$THUMB_SUFFIX").takeIf { segments.last() != "$id$THUMB_SUFFIX" }
    }

    private fun directorySize(dir: Path): Long {
        var total = 0L
        for (child in fileSystem.list(dir)) {
            if (child == tempDir) continue
            val metadata = fileSystem.metadataOrNull(child) ?: continue
            total += if (metadata.isDirectory) directorySize(child) else metadata.size
        }
        return total
    }

    private fun removeIfEmpty(dir: Path) {
        if (fileSystem.exists(dir) && fileSystem.list(dir).isEmpty()) fileSystem.delete(dir, mustExist = false)
    }

    private inner class LocalFileWriter(
        private val relativePath: String,
        private val target: Path,
        private val temp: Path,
        private val sink: Sink,
        private val limit: Long,
    ) : FileWriter {
        private var closed = false

        override var bytesWritten: Long = 0
            private set

        override suspend fun write(bytes: ByteArray, offset: Int, length: Int) {
            check(!closed) { "writer is closed" }
            if (bytesWritten + length > limit) {
                abort()
                throw FileTooLargeException(limit)
            }
            withContext(dispatchers.io) { sink.write(bytes, offset, offset + length) }
            bytesWritten += length
        }

        override suspend fun commit(): AppResult<StoredFile> = withContext(dispatchers.io) {
            check(!closed) { "writer is closed" }
            closed = true
            var moved = false
            try {
                appResultOf {
                    sink.close()
                    fileSystem.createDirectories(requireNotNull(target.parent) { "Target has no parent" })
                    fileSystem.atomicMove(temp, target)
                    moved = true
                    StoredFile(relativePath, bytesWritten)
                }
            } finally {
                if (!moved) fileSystem.delete(temp, mustExist = false)
            }
        }

        override suspend fun abort() {
            if (closed) return
            closed = true
            withContext(NonCancellable + dispatchers.io) {
                runCatching { sink.close() }
                fileSystem.delete(temp, mustExist = false)
            }
        }
    }

    private companion object {
        const val TEMP_DIR_NAME = ".tmp"
        const val THUMB_SUFFIX = ".thumb.jpg"
        const val COPY_BUFFER_BYTES = 64 * 1024
    }
}
