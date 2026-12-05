package com.vishruth.linq.net.server

import com.vishruth.linq.app.AppService
import com.vishruth.linq.data.ItemRepository

/** Numbers items from before schema version 2 once at startup, so they can be synced. Runs before the server. */
class SeqBackfillService(private val repository: ItemRepository) : AppService {
    override suspend fun start() {
        repository.backfillSeq()
    }

    override fun stop() = Unit
}
