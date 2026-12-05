package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.getOrNull
import com.vishruth.linq.core.info
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ImageHeader
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.PostItemRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Moves the bytes of IMAGE and FILE items (only images are checked by their bytes and get thumbnails). Uploads POST the metadata (idempotent) and then PUT the bytes;
 * downloads stream into the [fileStore] and only then mark the item READY. A transfer can be cancelled by item
 * id (when the item is deleted); its partial file is removed.
 */
internal class FileTransfers(
    private val repository: ItemRepository,
    private val fileStore: FileStore,
    private val tracker: TransferTracker,
    private val logger: Logger,
    private val onDownloaded: suspend (Item) -> Unit,
) {
    enum class Result { DONE, REVOKED, NETWORK_LOST }

    private val jobs = mutableMapOf<String, Job>()
    private val jobsLock = Mutex()

    /** Stops the transfer of [itemId], if one is running. */
    suspend fun cancel(itemId: String) {
        jobsLock.withLock { jobs[itemId] }?.cancel()
    }

    suspend fun upload(api: LinqApi, item: Item): Result = cancellable(item.id) { uploadNow(api, item) }

    suspend fun download(api: LinqApi, item: Item): Result = cancellable(item.id) { downloadNow(api, item) }

    private suspend fun uploadNow(api: LinqApi, item: Item): Result {
        val path = item.localPath
        val size = item.sizeBytes ?: path?.let { fileStore.sizeOf(it) }
        if (path == null || size == null) return permanentFailure(item, ErrorCodes.BAD_REQUEST, upload = true)
        val request = PostItemRequest(item.id, item.createdAt, item.type.name, null, item.fileName, item.mimeType, size)
        when (val posted = api.postItem(request)) {
            is AppResult.Failure -> return pushFailure(item, posted.apiErrorOrNull())
            is AppResult.Success -> posted.value.syncSeq?.let {
                repository.acknowledge(item.id, it)
                return Result.DONE
            }
        }
        tracker.start(item.id, TransferDirection.UPLOAD, size)
        try {
            val put = api.uploadFile(item.id, size, { fileStore.open(path).getOrNull() }) { tracker.progress(item.id, it) }
            return when (put) {
                is AppResult.Success -> {
                    put.value.syncSeq?.let { repository.acknowledge(item.id, it) }
                    Result.DONE
                }
                is AppResult.Failure -> pushFailure(item, put.apiErrorOrNull())
            }
        } finally {
            tracker.finish(item.id)
        }
    }

    private suspend fun downloadNow(api: LinqApi, item: Item): Result {
        val limit = minOf(item.sizeBytes ?: Constants.MAX_FILE_BYTES, Constants.MAX_FILE_BYTES)
        if (!fileStore.hasSpaceFor(limit)) return permanentFailure(item, ErrorCodes.INSUFFICIENT_STORAGE, upload = false)
        val writer = fileStore.openWriter(item.id, item.fileName ?: DEFAULT_NAME, item.mimeType, limit).getOrNull()
            ?: return permanentFailure(item, ErrorCodes.INTERNAL_ERROR, upload = false)
        tracker.start(item.id, TransferDirection.DOWNLOAD, item.sizeBytes)
        try {
            val result = api.downloadFile(item.id, { done, _ -> tracker.progress(item.id, done) }) { bytes, length ->
                writer.write(bytes, 0, length)
            }
            val downloaded = when (result) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> {
                    writer.abort()
                    return downloadFailure(item, result.apiErrorOrNull())
                }
            }
            val stored = writer.commit().getOrNull() ?: return Result.NETWORK_LOST
            // A FILE's real type is in its metadata (the laptop sends most files as octet-stream).
            var mimeType = item.mimeType ?: downloaded.mimeType
            if (item.type == ItemType.IMAGE) {
                val info = fileStore.imageInfo(stored.relativePath)
                if (info == null || info.pixels > ImageHeader.MAX_PIXELS) {
                    fileStore.delete(stored.relativePath)
                    return permanentFailure(item, ErrorCodes.UNSUPPORTED_MEDIA_TYPE, upload = false)
                }
                mimeType = info.format.mimeType
            }
            if (item.type == ItemType.IMAGE) fileStore.thumbnailFor(stored.relativePath)
            if (repository.markFileReady(item.id, stored.relativePath, stored.sizeBytes, mimeType) == null) {
                fileStore.delete(stored.relativePath)
                return Result.DONE
            }
            repository.get(item.id)?.let { onDownloaded(it) }
            return Result.DONE
        } catch (e: CancellationException) {
            withContext(NonCancellable) { writer.abort() }
            throw e
        } finally {
            tracker.finish(item.id)
        }
    }

    private suspend fun pushFailure(item: Item, error: ApiError?): Result {
        val code = (error as? ApiError.Server)?.code
        return when {
            error == ApiError.Unauthorized -> Result.REVOKED
            code == ErrorCodes.GONE -> {
                repository.markSynced(item.id)
                Result.DONE
            }
            code in PERMANENT_ERRORS -> permanentFailure(item, requireNotNull(code), upload = true)
            else -> Result.NETWORK_LOST
        }
    }

    private suspend fun downloadFailure(item: Item, error: ApiError?): Result {
        val code = (error as? ApiError.Server)?.code
        return when {
            error == ApiError.Unauthorized -> Result.REVOKED
            code == ErrorCodes.NOT_FOUND || code == ErrorCodes.GONE -> Result.DONE
            code in PERMANENT_ERRORS -> permanentFailure(item, requireNotNull(code), upload = false)
            else -> Result.NETWORK_LOST
        }
    }

    private suspend fun permanentFailure(item: Item, code: String, upload: Boolean): Result {
        logger.info(TAG, "File of item id=${item.id} failed permanently: $code")
        tracker.fail(item.id, code)
        if (upload) repository.markFailed(item.id) else repository.markFileFailed(item.id)
        return Result.DONE
    }

    /** Runs [block] as a child job registered under [itemId], so [cancel] can stop it. A cancel counts as DONE. */
    private suspend fun cancellable(itemId: String, block: suspend () -> Result): Result = coroutineScope {
        val job = async { block() }
        jobsLock.withLock { jobs[itemId] = job }
        try {
            job.await()
        } catch (e: CancellationException) {
            if (!currentCoroutineContext().isActive) throw e
            logger.info(TAG, "Transfer of item id=$itemId cancelled")
            Result.DONE
        } finally {
            withContext(NonCancellable) { jobsLock.withLock { jobs.remove(itemId) } }
        }
    }

    /** True for live items whose bytes still have to go up. */
    fun needsUpload(item: Item): Boolean = item.isFile && !item.isDeleted && item.fileStatus == FileStatus.READY

    companion object {
        private const val TAG = "Transfers"
        private const val DEFAULT_NAME = "file"
        val PERMANENT_ERRORS = setOf(
            ErrorCodes.BAD_REQUEST,
            ErrorCodes.UNSUPPORTED_TYPE,
            ErrorCodes.PAYLOAD_TOO_LARGE,
            ErrorCodes.FILE_TOO_LARGE,
            ErrorCodes.UNSUPPORTED_MEDIA_TYPE,
            ErrorCodes.INCOMPLETE_UPLOAD,
            ErrorCodes.EMPTY_FILE,
            ErrorCodes.INSUFFICIENT_STORAGE,
        )
    }
}
