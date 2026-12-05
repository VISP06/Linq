package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.platform.CaptureState
import com.vishruth.linq.platform.ClipboardCaptureControl
import com.vishruth.linq.ui.Strings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.Buffer

/**
 * Polls the clipboard and turns new text and images into LAPTOP items, which reach the phone through the event
 * stream.
 *
 * The clipboard is only read (and an image only decoded) when [sequence] says it changed since the last poll; if
 * the sequence is unavailable it is read on every poll. Whenever watching (re)starts, the current clipboard is the
 * baseline and is never captured. Content is captured only when its hash (SHA-256 of the text, or the pixel hash of
 * an image) differs from the last one seen and Linq did not write it itself. Content is never logged, only sizes.
 */
class ClipboardWatcher(
    private val source: ClipboardSource,
    private val sequence: ClipboardSequence,
    private val ownWrites: OwnWriteRegistry,
    private val repository: ItemRepository,
    private val fileStore: FileStore,
    private val captureEnabled: Flow<Boolean>,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val readDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val pollMillis: Long = POLL_MILLIS,
    private val slowPollMillis: Long = SLOW_POLL_MILLIS,
    private val newId: () -> String = { Uuid.random().toString() },
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ClipboardCaptureControl, AppService {
    private val paused = MutableStateFlow(false)
    private val mutableNotices = MutableSharedFlow<String>(extraBufferCapacity = NOTICE_BUFFER)

    override val notices: SharedFlow<String> = mutableNotices.asSharedFlow()
    private val mutableState = MutableStateFlow(CaptureState.DISABLED)
    private var job: Job? = null

    @Volatile
    private var lastCapturedImage: String? = null

    @Volatile
    private var baselineRequested = false

    /** The next read only records what is on the clipboard (as at start) instead of capturing it. */
    fun retakeBaseline() {
        baselineRequested = true
    }

    /** True when the watcher already captured the image with this pixel hash (Ctrl+V in Linq then skips it). */
    fun hasCapturedImage(pixelHash: String): Boolean = lastCapturedImage == pixelHash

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
        var lastSequence: Long? = null
        var failures = 0
        while (true) {
            if (baselineRequested) {
                baselineRequested = false
                baselineTaken = false
            }
            val currentSequence = sequence.current()
            val changed = currentSequence == null || currentSequence != lastSequence || !baselineTaken
            if (changed) {
                val read = withContext(readDispatcher) { source.read() }
                val hash = read.contentHash()
                when {
                    read == ClipboardRead.Busy || read == ClipboardRead.Error -> {
                        failures++
                        if (failures == SLOW_DOWN_AFTER_FAILURES) {
                            logger.info(TAG, "Clipboard unreadable $failures times in a row, polling slower")
                        }
                    }
                    else -> {
                        failures = 0
                        lastSequence = currentSequence
                        if (hash != null) {
                            if (baselineTaken && hash != lastHash && !ownWrites.isOwn(hash)) capture(read)
                            lastHash = hash
                        }
                        baselineTaken = true
                    }
                }
            }
            delay(if (failures >= SLOW_DOWN_AFTER_FAILURES) slowPollMillis else pollMillis)
        }
    }

    /** The hash used for change detection, or null for reads without content (empty, excluded). */
    private fun ClipboardRead.contentHash(): String? = when (this) {
        is ClipboardRead.Text -> sha256Of(text)
        is ClipboardRead.Image -> pixelHash
        is ClipboardRead.ImageTooLarge -> pixelHash
        else -> null
    }

    private suspend fun capture(read: ClipboardRead) {
        when (read) {
            is ClipboardRead.Text -> capture(read.text)
            is ClipboardRead.Image -> captureImage(read)
            is ClipboardRead.ImageTooLarge -> {
                logger.info(TAG, "Clipboard image of ${read.pixels} pixels / ${read.pngBytes} bytes is over the limit")
                val megabytes = read.pngBytes?.let { (it + MEGABYTE - 1) / MEGABYTE }
                mutableNotices.tryEmit(
                    if (megabytes != null) Strings.imageTooLarge(megabytes) else Strings.imageTooManyPixels(read.pixels / MEGAPIXEL),
                )
            }
            else -> Unit
        }
    }

    private suspend fun captureImage(read: ClipboardRead.Image) {
        val id = newId()
        val now = clock.nowMillis()
        val name = "Screenshot ${screenshotTime.format(Instant.ofEpochMilli(now).atZone(zone))}.png"
        val stored = when (val saved = fileStore.save(id, name, PNG_MIME, Buffer().apply { write(read.png) })) {
            is AppResult.Success -> saved.value
            is AppResult.Failure -> {
                logger.info(TAG, "Could not store a clipboard image of ${read.png.size} bytes")
                return
            }
        }
        fileStore.thumbnailFor(stored.relativePath)
        lastCapturedImage = read.pixelHash
        val item = Item(
            id = id,
            createdAt = now,
            source = DeviceSource.LAPTOP,
            type = ItemType.IMAGE,
            fileName = stored.relativePath.substringAfter('/'),
            mimeType = PNG_MIME,
            sizeBytes = stored.sizeBytes,
            localPath = stored.relativePath,
            syncStatus = SyncStatus.SYNCED,
            fileStatus = FileStatus.READY,
        )
        repository.insert(item)
        logger.info(TAG, "Captured clipboard image id=$id ${read.width}x${read.height} size=${stored.sizeBytes}")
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
        private const val PNG_MIME = "image/png"
        private const val NOTICE_BUFFER = 8
        private const val MEGABYTE = 1024L * 1024
        private const val MEGAPIXEL = 1_000_000L
        private val screenshotTime: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss")
    }
}
