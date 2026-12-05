package com.vishruth.linq.data

import com.vishruth.linq.core.AppDispatchers
import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.appResultOf
import kotlin.uuid.Uuid
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.Source
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/**
 * [FileStore] backed by the platform file system under [rootDir].
 * Files are written to a temp file first and then moved into place atomically.
 */
class LocalFileStore(
    rootDir: String,
    private val dispatchers: AppDispatchers,
    private val maxFileBytes: Long = Constants.MAX_FILE_BYTES,
) : FileStore {
    private val root = Path(rootDir)
    private val tempDir = Path(root, TEMP_DIR_NAME)
    private val fileSystem = SystemFileSystem

    override suspend fun save(
        id: String,
        fileName: String,
        mimeType: String?,
        source: Source,
    ): AppResult<StoredFile> = withContext(dispatchers.io) {
        if (!StorePath.isValidId(id)) return@withContext AppResult.Failure(AppError("Invalid item id"))
        val safeName = FileNameSanitizer.sanitize(fileName, mimeType)
        val relativePath = "$id/$safeName"
        val target = Path(root, id, safeName)
        val temp = Path(tempDir, "${Uuid.random()}.part")
        var moved = false
        try {
            appResultOf {
                fileSystem.createDirectories(tempDir)
                fileSystem.createDirectories(requireNotNull(target.parent) { "Target has no parent" })
                val size = copyLimited(source, temp)
                fileSystem.atomicMove(temp, target)
                moved = true
                StoredFile(relativePath, size)
            }
        } finally {
            if (!moved) fileSystem.delete(temp, mustExist = false)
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

    override suspend fun thumbnailFor(path: String, maxPx: Int): ByteArray? = withContext(dispatchers.io) {
        val file = StorePath.resolveOrNull(root, path) ?: return@withContext null
        if (maxPx <= 0 || !fileSystem.exists(file)) return@withContext null
        createThumbnail(file.toString(), maxPx)
    }

    private suspend fun copyLimited(source: Source, temp: Path): Long {
        val context = currentCoroutineContext()
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        fileSystem.sink(temp).buffered().use { sink ->
            while (true) {
                context.ensureActive()
                val read = source.readAtMostTo(buffer, 0, buffer.size)
                if (read == -1) break
                total += read
                if (total > maxFileBytes) throw FileTooLargeException(maxFileBytes)
                sink.write(buffer, 0, read)
            }
        }
        return total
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

    private companion object {
        const val TEMP_DIR_NAME = ".tmp"
        const val COPY_BUFFER_BYTES = 64 * 1024
    }
}
