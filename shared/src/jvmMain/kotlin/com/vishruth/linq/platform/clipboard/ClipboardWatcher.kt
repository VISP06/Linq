package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.platform.CaptureState
import com.vishruth.linq.platform.ClipboardCaptureControl
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Polls the clipboard and turns new text into LAPTOP items, which reach the phone through the event stream.
 *
 * Whenever watching (re)starts, the current clipboard is taken as the baseline and never captured. A text is
 * captured only when its hash differs from the last one seen and Linq did not write it itself. Clipboard content
 * is never logged, only lengths and counts.
 */
class ClipboardWatcher(
    private val source: ClipboardSource,
    private val ownWrites: OwnWriteRegistry,
    private val repository: ItemRepository,
    private val captureEnabled: Flow<Boolean>,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val readDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val pollMillis: Long = POLL_MILLIS,
    private val slowPollMillis: Long = SLOW_POLL_MILLIS,
    private val newId: () -> String = { Uuid.random().toString() },
) : ClipboardCaptureControl, AppService {
    private val paused = MutableStateFlow(false)
    private val mutableState = MutableStateFlow(CaptureState.DISABLED)
    private var job: Job? = null

    override val state: StateFlow<CaptureState> = mutableState.asStateFlow()

    override fun setPaused(paused: Boolean) {
        this.paused.value = paused
    }

    override suspend fun start() {
        if (job != null) return
        job = scope.launch {
            combine(captureEnabled, paused) { enabled, isPaused ->
                when {
                    !enabled -> CaptureState.DISABLED
                    isPaused -> CaptureState.PAUSED
                    else -> CaptureState.RUNNING
                }
            }.distinctUntilChanged().collectLatest { state ->
                mutableState.value = state
                if (state == CaptureState.RUNNING) watch()
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun watch() {
        var baselineTaken = false
        var lastHash: String? = null
        var failures = 0
        while (true) {
            when (val read = withContext(readDispatcher) { source.readText() }) {
                is ClipboardRead.Text -> {
                    failures = 0
                    val hash = sha256Of(read.text)
                    if (baselineTaken && hash != lastHash && !ownWrites.isOwn(hash)) capture(read.text)
                    lastHash = hash
                    baselineTaken = true
                }
                ClipboardRead.Empty, ClipboardRead.Excluded -> {
                    failures = 0
                    baselineTaken = true
                }
                ClipboardRead.Busy, ClipboardRead.Error -> {
                    failures++
                    if (failures == SLOW_DOWN_AFTER_FAILURES) {
                        logger.info(TAG, "Clipboard unreadable $failures times in a row, polling slower")
                    }
                }
            }
            delay(if (failures >= SLOW_DOWN_AFTER_FAILURES) slowPollMillis else pollMillis)
        }
    }

    private suspend fun capture(text: String) {
        if (text.isBlank()) return
        val size = text.encodeToByteArray().size
        if (size > Constants.MAX_TEXT_BYTES) {
            logger.info(TAG, "Clipboard text of $size bytes is over the limit, not captured")
            return
        }
        val type = LinkDetector.typeOf(text)
        val item = Item(
            id = newId(),
            createdAt = clock.nowMillis(),
            source = DeviceSource.LAPTOP,
            type = type,
            text = if (type == ItemType.LINK) text.trim() else text,
            syncStatus = SyncStatus.SYNCED,
        )
        repository.insert(item)
        logger.info(TAG, "Captured clipboard item id=${item.id} type=$type length=${text.length}")
    }

    companion object {
        const val POLL_MILLIS = 500L
        const val SLOW_POLL_MILLIS = 2_000L
        const val SLOW_DOWN_AFTER_FAILURES = 20
        private const val TAG = "Clipboard"
    }
}
