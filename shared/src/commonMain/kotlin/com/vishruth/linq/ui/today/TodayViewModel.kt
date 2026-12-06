package com.vishruth.linq.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.appResultOf
import com.vishruth.linq.core.systemZoneId
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.debug.SampleData
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.model.filteredBy
import com.vishruth.linq.model.isRiskyForOpen
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.FileImporter
import com.vishruth.linq.platform.FileOpener
import com.vishruth.linq.platform.FileSaver
import com.vishruth.linq.platform.ImageClipboard
import com.vishruth.linq.platform.OpenResult
import com.vishruth.linq.platform.SaveResult
import com.vishruth.linq.platform.UriOpener
import com.vishruth.linq.ui.history.groupByDay
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.update.UpdateController
import kotlin.uuid.Uuid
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
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which items a [TodayViewModel] shows: today's feed, or History (older days, grouped). */
enum class Feed { TODAY, HISTORY }

/**
 * State holder for the Today screen and, with [Feed.HISTORY], the History screen (same cards and actions). Observes today's items from the repository, applies the filter,
 * and handles every user action through [onEvent].
 *
 * A deleted item is hidden from the feed at once, but it is only deleted in the repository (tombstone and file
 * removal) after [undoWindowMillis], so Undo just cancels the timer. [purgeScope] outlives this ViewModel and
 * finishes pending deletions when the ViewModel is cleared.
 */
class TodayViewModel(
    private val repository: ItemRepository,
    private val clipboard: ClipboardManager,
    private val uriOpener: UriOpener,
    private val clock: Clock,
    private val localSource: DeviceSource,
    private val sampleData: SampleData?,
    private val purgeScope: CoroutineScope,
    private val connection: StateFlow<ConnectionState>,
    private val requestSync: () -> Unit,
    private val transfers: TransferTracker? = null,
    private val imageClipboard: ImageClipboard? = null,
    private val fileSaver: FileSaver? = null,
    private val notices: Flow<String> = emptyFlow(),
    private val fileOpener: FileOpener? = null,
    private val fileImporter: FileImporter? = null,
    private val feed: Feed = Feed.TODAY,
    private val zoneId: () -> String = ::systemZoneId,
    private val shiftClock: (() -> Unit)? = null,
    private val connectionError: StateFlow<ConnectionError?>? = null,
    private val findLaptop: (() -> Unit)? = null,
    private val updates: UpdateController? = null,
    private val undoWindowMillis: Long = UNDO_WINDOW_MILLIS,
    private val newId: () -> String = { Uuid.random().toString() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        TodayUiState(
            debugToolsEnabled = sampleData != null,
            showSyncStatus = localSource == DeviceSource.PHONE,
            canAddFiles = fileImporter != null && feed == Feed.TODAY,
            canShiftClock = shiftClock != null,
            canFindLaptop = findLaptop != null,
        ),
    )
    val uiState: StateFlow<TodayUiState> = mutableState.asStateFlow()

    private val hiddenIds = MutableStateFlow<Set<String>>(emptySet())
    private val pendingDeletes = mutableMapOf<String, Job>()
    private var nextMessageKey = 0L

    init {
        viewModelScope.launch {
            connection.collect { state -> mutableState.update { it.copy(connection = state) } }
        }
        updates?.let { controller ->
            viewModelScope.launch {
                combine(controller.status, controller.dismissedTag) { status, dismissed -> UpdateController.pillRelease(status, dismissed) }
                    .collect { release -> mutableState.update { it.copy(updateRelease = release) } }
            }
        }
        connectionError?.let { errors ->
            viewModelScope.launch { errors.collect { error -> mutableState.update { it.copy(connectionError = error) } } }
        }
        viewModelScope.launch { notices.collect { text -> post(MessageType.NOTICE, detail = text) } }
        transfers?.let { tracker ->
            viewModelScope.launch { tracker.transfers.collect { map -> mutableState.update { it.copy(transfers = map) } } }
            viewModelScope.launch { tracker.failures.collect { map -> mutableState.update { it.copy(fileFailures = map) } } }
        }
        viewModelScope.launch {
            mutableState.map { it.filter }.distinctUntilChanged().collectLatest { filter ->
                val source = if (feed == Feed.TODAY) repository.observeToday() else repository.observeHistory()
                combine(source.map { it.filteredBy(filter) }, hiddenIds) { items, hidden ->
                    items.filter { it.id !in hidden }
                }.collect { items ->
                    val groups = if (feed == Feed.HISTORY) groupByDay(items, clock.nowMillis(), zoneId()) else emptyList()
                    mutableState.update { it.copy(items = items, groups = groups, isLoaded = true) }
                }
            }
        }
    }

    fun onEvent(event: TodayEvent) {
        when (event) {
            is TodayEvent.InputChanged -> mutableState.update { it.copy(inputText = event.text) }
            TodayEvent.Send -> send()
            is TodayEvent.FilterSelected -> mutableState.update { it.copy(filter = event.filter) }
            is TodayEvent.CopyText -> copy(event.item)
            is TodayEvent.OpenLink -> open(event.item)
            is TodayEvent.Delete -> delete(event.item)
            is TodayEvent.UndoDelete -> undoDelete(event.itemId)
            is TodayEvent.Retry -> retry(event.item)
            is TodayEvent.CopyImage -> copyImage(event.item)
            is TodayEvent.Save -> requestSave(event.item)
            TodayEvent.ConfirmRiskySave -> mutableState.value.riskySaveItem?.let {
                mutableState.update { state -> state.copy(riskySaveItem = null) }
                save(it)
            }
            TodayEvent.DismissRiskySave -> mutableState.update { it.copy(riskySaveItem = null) }
            is TodayEvent.OpenFile -> openFile(event.item)
            TodayEvent.AddFiles -> fileImporter?.pickFiles()
            is TodayEvent.OpenPreview -> mutableState.update { it.copy(previewItem = event.item) }
            TodayEvent.ClosePreview -> mutableState.update { it.copy(previewItem = null) }
            is TodayEvent.MessageShown -> mutableState.update {
                if (it.message?.key == event.key) it.copy(message = null) else it
            }
            TodayEvent.AddSampleItems -> runDebug { sampleData?.addSamples() }
            TodayEvent.ClearAll -> runDebug { clearAll() }
            TodayEvent.ShiftClock -> shiftClock?.invoke()
            TodayEvent.FindLaptop -> findLaptop?.invoke()
            TodayEvent.OpenUpdate -> updates?.let { if (!it.openLatestRelease()) post(MessageType.OPEN_FAILED) }
            TodayEvent.DismissUpdate -> mutableState.value.updateRelease?.let { release -> updates?.dismiss(release.tag) }
        }
    }

    override fun onCleared() {
        flushPendingDeletes()
    }

    /** Stops the undo timers and deletes all pending items right away. */
    internal fun flushPendingDeletes() {
        val ids = pendingDeletes.keys.toList()
        pendingDeletes.values.forEach { it.cancel() }
        pendingDeletes.clear()
        ids.forEach { id -> purgeScope.launch { repository.delete(id) } }
    }

    private fun send() {
        val text = mutableState.value.inputText.trim()
        if (text.isEmpty()) return
        if (text.encodeToByteArray().size > Constants.MAX_TEXT_BYTES) {
            post(MessageType.TEXT_TOO_LARGE)
            return
        }
        val item = Item(
            id = newId(),
            createdAt = clock.nowMillis(),
            source = localSource,
            type = LinkDetector.typeOf(text),
            text = text,
            syncStatus = if (localSource == DeviceSource.PHONE) SyncStatus.PENDING else SyncStatus.SYNCED,
        )
        viewModelScope.launch {
            when (appResultOf { repository.insert(item) }) {
                is AppResult.Success -> {
                    mutableState.update { it.copy(inputText = "") }
                    requestSync()
                }
                is AppResult.Failure -> post(MessageType.ERROR)
            }
        }
    }

    private fun copy(item: Item) {
        val text = item.text ?: return
        post(if (clipboard.copyText(text)) MessageType.COPIED else MessageType.COPY_FAILED)
    }

    private fun open(item: Item) {
        val text = item.text?.trim() ?: return
        if (!uriOpener.open(text)) post(MessageType.OPEN_FAILED)
    }

    private fun delete(item: Item) {
        if (pendingDeletes.containsKey(item.id)) return
        hiddenIds.update { it + item.id }
        pendingDeletes[item.id] = viewModelScope.launch {
            delay(undoWindowMillis)
            val result = appResultOf { repository.delete(item.id) }
            pendingDeletes.remove(item.id)
            hiddenIds.update { it - item.id }
            if (result is AppResult.Failure) post(MessageType.ERROR) else requestSync()
        }
        post(MessageType.DELETED, item.id)
    }

    /** A failed download goes back to MISSING (downloaded again), a failed send back to PENDING. */
    private fun retry(item: Item) {
        viewModelScope.launch {
            transfers?.clearFailure(item.id)
            val reset = appResultOf {
                if (item.fileStatus == FileStatus.FAILED) repository.markFileMissing(item.id) else repository.markPending(item.id)
            }
            if (reset is AppResult.Failure) post(MessageType.ERROR) else requestSync()
        }
    }

    private fun copyImage(item: Item) {
        val clipboard = imageClipboard ?: return
        viewModelScope.launch {
            val copied = appResultOf { clipboard.copyImage(item) }
            val ok = copied is AppResult.Success && copied.value is AppResult.Success
            post(if (ok) MessageType.IMAGE_COPIED else MessageType.IMAGE_COPY_FAILED)
        }
    }

    /** A file that can run code is only saved after the user confirms the dialog. */
    private fun requestSave(item: Item) {
        if (fileSaver == null) return
        if (item.type == ItemType.FILE && isRiskyForOpen(item.fileName.orEmpty())) {
            mutableState.update { it.copy(riskySaveItem = item) }
        } else {
            save(item)
        }
    }

    private fun save(item: Item) {
        val saver = fileSaver ?: return
        viewModelScope.launch {
            when (val result = appResultOf { saver.save(item) }) {
                is AppResult.Failure -> post(MessageType.SAVE_FAILED)
                is AppResult.Success -> when (val saved = result.value) {
                    is SaveResult.Saved -> post(MessageType.SAVED, detail = saved.location, fileName = saved.fileName)
                    SaveResult.Cancelled -> Unit
                    SaveResult.PermissionDenied -> post(MessageType.SAVE_PERMISSION_DENIED)
            SaveResult.AccessDenied -> post(MessageType.SAVE_ACCESS_DENIED)
                    SaveResult.NoSpace -> post(MessageType.SAVE_NO_SPACE)
                    SaveResult.Failed -> post(MessageType.SAVE_FAILED)
                }
            }
        }
    }

    private fun openFile(item: Item) {
        val opener = fileOpener ?: return
        viewModelScope.launch {
            val type = when (val result = appResultOf { opener.open(item) }) {
                is AppResult.Failure -> MessageType.OPEN_FILE_FAILED
                is AppResult.Success -> when (result.value) {
                    OpenResult.Opened -> null
                    OpenResult.NoApp -> MessageType.OPEN_FILE_NO_APP
                    OpenResult.Blocked -> MessageType.OPEN_FILE_BLOCKED
                    OpenResult.Failed -> MessageType.OPEN_FILE_FAILED
                }
            }
            type?.let { post(it) }
        }
    }

    private fun undoDelete(itemId: String) {
        pendingDeletes.remove(itemId)?.cancel() ?: return
        hiddenIds.update { it - itemId }
    }

    private suspend fun clearAll(): AppResult<Int> {
        pendingDeletes.values.forEach { it.cancel() }
        pendingDeletes.clear()
        hiddenIds.value = emptySet()
        return appResultOf { repository.deleteAll() }
    }

    private fun runDebug(action: suspend () -> AppResult<Int>?) {
        if (sampleData == null) return
        viewModelScope.launch {
            val failed = when (val result = appResultOf { action() }) {
                is AppResult.Failure -> true
                is AppResult.Success -> result.value is AppResult.Failure
            }
            if (failed) post(MessageType.ERROR)
        }
    }

    private fun post(type: MessageType, itemId: String? = null, detail: String? = null, fileName: String? = null) {
        mutableState.update { it.copy(message = UiMessage(nextMessageKey++, type, itemId, detail, fileName)) }
    }

    companion object {
        const val UNDO_WINDOW_MILLIS = 5_000L
    }
}
