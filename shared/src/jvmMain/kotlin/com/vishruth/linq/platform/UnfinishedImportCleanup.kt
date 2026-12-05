package com.vishruth.linq.platform

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus

/**
 * Desktop start: removes items whose import was cut off when the app last quit (PENDING laptop files whose bytes
 * never arrived). They were never numbered, so the phone never saw them.
 */
class UnfinishedImportCleanup(private val repository: ItemRepository, private val logger: Logger) : AppService {
    override suspend fun start() {
        val unfinished = repository.getPending().filter {
            it.source == DeviceSource.LAPTOP && it.fileStatus == FileStatus.MISSING && it.syncSeq == null && !it.isDeleted
        }
        unfinished.forEach { repository.delete(it.id) }
        if (unfinished.isNotEmpty()) logger.info(TAG, "Removed ${unfinished.size} unfinished imports")
    }

    override fun stop() = Unit

    private companion object {
        const val TAG = "Import"
    }
}
