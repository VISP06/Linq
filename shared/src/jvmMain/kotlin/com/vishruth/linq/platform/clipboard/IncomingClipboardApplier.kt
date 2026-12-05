package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream

/**
 * Puts the newest text, link or image a phone sent onto the Windows clipboard, when "Auto-copy incoming" is on.
 * Only items created in the last [maxAgeMillis] are copied, so a flushed offline queue does not overwrite what
 * the user copied meanwhile. The write is recorded in [ownWrites] (text hash or pixel hash) so the watcher does
 * not send it back.
 */
class IncomingClipboardApplier(
    private val incoming: Flow<List<Item>>,
    private val autoCopy: Flow<Boolean>,
    private val sink: ClipboardSink,
    private val ownWrites: OwnWriteRegistry,
    private val fileStore: FileStore,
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
                val newest = batch.filter(::isCopyable).maxByOrNull { it.createdAt } ?: return@collect
                if (clock.nowMillis() - newest.createdAt > maxAgeMillis) return@collect
                val written = withContext(writeDispatcher) { if (newest.type == ItemType.IMAGE) copyImage(newest) else copyText(newest) }
                logger.info(TAG, "Incoming item id=${newest.id} ${if (written) "copied" else "not copied"}")
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    private fun isCopyable(item: Item): Boolean = !item.isDeleted && when (item.type) {
        ItemType.TEXT, ItemType.LINK -> item.text != null
        ItemType.IMAGE -> item.fileStatus == FileStatus.READY && item.localPath != null
        ItemType.FILE -> false
    }

    private fun copyText(item: Item): Boolean {
        val text = item.text ?: return false
        ownWrites.record(text)
        return sink.writeText(text)
    }

    private suspend fun copyImage(item: Item): Boolean {
        val path = item.localPath ?: return false
        val source = (fileStore.open(path) as? AppResult.Success)?.value ?: return false
        val image = source.use { ClipboardImages.decode(it.asInputStream()) } ?: return false
        ownWrites.recordHash(ClipboardImages.pixelHash(image))
        return sink.writeImage(image)
    }

    companion object {
        const val MAX_AGE_MILLIS = 2 * 60_000L
        private const val TAG = "Clipboard"
    }
}
