package com.vishruth.linq.app

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ItemRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What one cleanup run removed. */
data class CleanupReport(val expiredRows: Int = 0, val staleRows: Int = 0, val orphanFolders: Int = 0, val tempFiles: Int = 0)

/**
 * Keeps both devices small, on its own and without telling the other device (each one purges independently):
 * at start and then every [intervalMillis] it purges rows (tombstones included) and their files older than
 * [retentionDays], file rows that never got their bytes and are older than [orphanAgeMillis] (a dead upload or
 * import), folders in the file store that no row owns and that are older than [orphanAgeMillis] (for example
 * after a crash between writing a file and saving its row), and stale temp files.
 */
class CleanupService(
    private val repository: ItemRepository,
    private val fileStore: FileStore,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val retentionDays: Int = RETENTION_DAYS,
    private val orphanAgeMillis: Long = ORPHAN_AGE_MILLIS,
    private val intervalMillis: Long = INTERVAL_MILLIS,
) : AppService {
    private val mutex = Mutex()
    private var job: Job? = null
    private var lastRunMillis: Long? = null

    override suspend fun start() {
        if (job != null) return
        job = scope.launch {
            while (true) {
                runNow()
                delay(intervalMillis)
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    /** Runs unless a run finished less than [intervalMillis] ago (the Android sync service calls this). */
    suspend fun runIfDue(): CleanupReport? = mutex.withLock {
        val last = lastRunMillis
        if (last != null && clock.nowMillis() - last < intervalMillis) null else runLocked()
    }

    suspend fun runNow(): CleanupReport = mutex.withLock { runLocked() }

    private suspend fun runLocked(): CleanupReport {
        val now = clock.nowMillis()
        val orphanCutoff = now - orphanAgeMillis
        val expired = repository.deleteOlderThan(retentionDays)
        val stale = repository.purgeStaleMissing(orphanCutoff)
        val owners = repository.fileOwnerIds()
        val orphans = fileStore.storedIds().filter { it.id !in owners && (it.lastModifiedMillis ?: 0L) < orphanCutoff }
        orphans.forEach { fileStore.deleteStored(it.id) }
        val temp = fileStore.sweepTemp(orphanCutoff)
        lastRunMillis = now
        return CleanupReport(expired, stale, orphans.size, temp).also { report ->
            if (report != CleanupReport()) logger.info(TAG, "Cleanup removed $report")
        }
    }

    companion object {
        const val RETENTION_DAYS = 7
        const val ORPHAN_AGE_MILLIS = 24L * 60 * 60 * 1000
        const val INTERVAL_MILLIS = 24L * 60 * 60 * 1000
        private const val TAG = "Cleanup"
    }
}
