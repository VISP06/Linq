package com.vishruth.linq.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.appResultOf
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.debug.SampleData
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.LinkDetector
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.model.filteredBy
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.UriOpener
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder for the Today screen. Observes today's items from the repository, applies the filter,
 * and handles every user action through [onEvent].
 *
 * A deleted item leaves the feed at once, but its file is kept for [undoWindowMillis] so the delete can be undone.
 * [purgeScope] outlives this ViewModel and finishes pending file deletions when the ViewModel is cleared.
 */
class TodayViewModel(
    private val repository: ItemRepository,
    private val clipboard: ClipboardManager,
    private val uriOpener: UriOpener,
    private val clock: Clock,
    private val localSource: DeviceSource,
    private val sampleData: SampleData?,
    private val purgeScope: CoroutineScope,
    private val undoWindowMillis: Long = UNDO_WINDOW_MILLIS,
    private val newId: () -> String = { Uuid.random().toString() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(TodayUiState(debugToolsEnabled = sampleData != null))
    val uiState: StateFlow<TodayUiState> = mutableState.asStateFlow()

    private class PendingDelete(val item: Item, val purgeJob: Job)

    private val pendingDeletes = mutableMapOf<String, PendingDelete>()
    private var nextMessageKey = 0L

    init {
        viewModelScope.launch {
            mutableState.map { it.filter }.distinctUntilChanged().collectLatest { filter ->
                repository.observeToday().map { it.filteredBy(filter) }.collect { items ->
                    mutableState.update { it.copy(items = items, isLoaded = true) }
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
            is TodayEvent.MessageShown -> mutableState.update {
                if (it.message?.key == event.key) it.copy(message = null) else it
            }
            TodayEvent.AddSampleItems -> runDebug { sampleData?.addSamples() }
            TodayEvent.ClearAll -> runDebug { clearAll() }
        }
    }

    override fun onCleared() {
        flushPendingDeletes()
    }

    /** Stops the undo timers and deletes the files of all pending deletes right away. */
    internal fun flushPendingDeletes() {
        pendingDeletes.values.forEach { pending ->
            pending.purgeJob.cancel()
            purgeScope.launch { repository.purgeFile(pending.item) }
        }
        pendingDeletes.clear()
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
            syncStatus = SyncStatus.PENDING,
        )
        viewModelScope.launch {
            when (appResultOf { repository.insert(item) }) {
                is AppResult.Success -> mutableState.update { it.copy(inputText = "") }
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
        viewModelScope.launch {
            val removed = when (val result = appResultOf { repository.removeRow(item.id) }) {
                is AppResult.Success -> result.value ?: return@launch
                is AppResult.Failure -> return@launch post(MessageType.ERROR)
            }
            val purgeJob = launch {
                delay(undoWindowMillis)
                pendingDeletes.remove(removed.id)
                repository.purgeFile(removed)
            }
            pendingDeletes[removed.id] = PendingDelete(removed, purgeJob)
            post(MessageType.DELETED, removed.id)
        }
    }

    private fun undoDelete(itemId: String) {
        val pending = pendingDeletes.remove(itemId) ?: return
        pending.purgeJob.cancel()
        viewModelScope.launch {
            if (appResultOf { repository.insert(pending.item) } is AppResult.Failure) post(MessageType.ERROR)
        }
    }

    private suspend fun clearAll(): AppResult<Int> = appResultOf {
        val pending = pendingDeletes.values.toList()
        pendingDeletes.clear()
        pending.forEach {
            it.purgeJob.cancel()
            repository.purgeFile(it.item)
        }
        repository.deleteAll()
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

    private fun post(type: MessageType, itemId: String? = null) {
        mutableState.update { it.copy(message = UiMessage(nextMessageKey++, type, itemId)) }
    }

    companion object {
        const val UNDO_WINDOW_MILLIS = 5_000L
    }
}
