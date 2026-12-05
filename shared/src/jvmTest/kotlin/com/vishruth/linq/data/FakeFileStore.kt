package com.vishruth.linq.data

import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import kotlinx.io.Source

class FakeFileStore : FileStore {
    val deleted = mutableListOf<String>()

    override suspend fun save(id: String, fileName: String, mimeType: String?, source: Source): AppResult<StoredFile> =
        AppResult.Failure(AppError("not supported"))

    override suspend fun open(path: String): AppResult<Source> = AppResult.Failure(AppError("not supported"))

    override suspend fun delete(path: String): AppResult<Boolean> {
        deleted += path
        return AppResult.Success(true)
    }

    override suspend fun sizeOf(path: String): Long? = null

    override suspend fun totalSize(): Long = 0L

    override suspend fun thumbnailFor(path: String, maxPx: Int): ByteArray? = null
}
