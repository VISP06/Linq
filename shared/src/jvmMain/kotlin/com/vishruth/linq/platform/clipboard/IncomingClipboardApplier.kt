package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Puts the newest text or link a phone sent onto the Windows clipboard, when "Auto-copy incoming" is on.
 * Only items created in the last [maxAgeMillis] are copied, so a flushed offline queue does not overwrite what
 * the user copied meanwhile. The write is recorded in [ownWrites] so the watcher does not send it back.
 */
class IncomingClipboardApplier(
    private val incoming: Flow<List<Item>>,
    private val autoCopy: Flow<Boolean>,
    private val sink: ClipboardSink,
    private val ownWrites: OwnWriteRegistry,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val writeDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val maxAgeMillis: Long = MAX_AGE_MILLIS,
) : AppService {
    private var job: Job? = null

    override suspend fun start() {
        if (job != null) return
        job = scope.launch {
            incoming.collect { batch ->
                if (!autoCopy.first()) return@collect
                val newest = batch
                    .filter { !it.isDeleted && (it.type == ItemType.TEXT || it.type == ItemType.LINK) && it.text != null }
                    .maxByOrNull { it.createdAt }
                    ?: return@collect
                if (clock.nowMillis() - newest.createdAt > maxAgeMillis) return@collect
                val text = newest.text ?: return@collect
                ownWrites.record(text)
                val written = withContext(writeDispatcher) { sink.writeText(text) }
                logger.info(TAG, "Incoming item id=${newest.id} ${if (written) "copied" else "not copied (clipboard busy)"}")
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        const val MAX_AGE_MILLIS = 2 * 60_000L
        private const val TAG = "Clipboard"
    }
}
