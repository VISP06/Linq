package com.vishruth.linq.net.client

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.ApplyResult
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.data.SyncSettings
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ConnectionStatus
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ItemDto
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.WsEvent
import com.vishruth.linq.net.toItemOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The phone's sync loop. While paired it repeats: open the event WebSocket, pull everything after the cursor,
 * then push pending items and apply live events until the connection drops. Failures are retried with
 * [backoff]; [kick] skips the wait.
 *
 * The cursor only ever moves on data received from the laptop (pull pages and events), never on the ack of
 * the phone's own POST, because lower sequence numbers may not have arrived yet.
 *
 * [incoming] emits the laptop's TEXT/LINK items that were really new on the phone (not echoes or duplicates),
 * one batch per pull page or live event. The first pull from cursor 0 (a fresh pairing) emits nothing, so
 * pairing does not flood the phone with notifications for old items.
 */
class SyncEngine(
    private val pairing: PairingRepository,
    private val apiFactory: LinqApiFactory,
    private val repository: ItemRepository,
    private val settings: SyncSettings,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val backoff: BackoffPolicy = BackoffPolicy(),
    private val pageSize: Int = PAGE_SIZE,
) : ConnectionStatus, AppService {
    private enum class Phase { UNPAIRED, SEARCHING, CONNECTED, OFFLINE }

    private sealed interface Outcome {
        data object Revoked : Outcome

        data class Lost(val wasConnected: Boolean) : Outcome
    }

    private val phase = MutableStateFlow(Phase.UNPAIRED)
    private val kicks = Channel<Unit>(Channel.CONFLATED)
    private val mutableIncoming = MutableSharedFlow<IncomingBatch>(extraBufferCapacity = INCOMING_BUFFER)
    val incoming: SharedFlow<IncomingBatch> = mutableIncoming.asSharedFlow()
    private var job: Job? = null
    private var cursor = 0L

    override val state: StateFlow<ConnectionState> =
        combine(phase, repository.observePending().map { it.isNotEmpty() }.distinctUntilChanged()) { phase, hasPending ->
            when (phase) {
                Phase.CONNECTED -> ConnectionState.CONNECTED
                Phase.SEARCHING -> ConnectionState.SEARCHING
                Phase.OFFLINE -> if (hasPending) ConnectionState.QUEUED else ConnectionState.OFFLINE
                Phase.UNPAIRED -> ConnectionState.OFFLINE
            }
        }.stateIn(scope, SharingStarted.Eagerly, ConnectionState.OFFLINE)

    override fun setForeground(inForeground: Boolean) {
        if (inForeground) kick()
    }

    override fun kick() {
        kicks.trySend(Unit)
    }

    override suspend fun start() {
        if (job != null) return
        job = scope.launch {
            pairing.pairingState
                .map { (it as? PairingState.Paired)?.info }
                .distinctUntilChanged()
                .collectLatest { info ->
                    if (info == null) phase.value = Phase.UNPAIRED else runWhilePaired(info)
                }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
        phase.value = Phase.UNPAIRED
    }

    private suspend fun runWhilePaired(info: PairingInfo) {
        val api = apiFactory.create(ServerAddress(info.host, info.port), info.token)
        var attempt = 0
        phase.value = Phase.SEARCHING
        while (true) {
            kicks.tryReceive()
            when (val outcome = session(api)) {
                Outcome.Revoked -> {
                    phase.value = Phase.UNPAIRED
                    pairing.onRevoked(info.token)
                    return
                }
                is Outcome.Lost -> if (outcome.wasConnected) attempt = 0
            }
            phase.value = Phase.OFFLINE
            withTimeoutOrNull(backoff.delayMillis(attempt++)) { kicks.receive() }
        }
    }

    private suspend fun session(api: LinqApi): Outcome {
        val stream = when (val opened = api.openEvents(settings.loadDeviceName())) {
            is AppResult.Success -> opened.value
            is AppResult.Failure -> return failureOutcome(opened.apiErrorOrNull(), wasConnected = false)
        }
        try {
            pull(api)?.let { return it }
            phase.value = Phase.CONNECTED
            logger.info(TAG, "Connected, cursor=$cursor")
            return coroutineScope {
                val receiver = async { receiveEvents(stream) }
                val pusher = async { pushPending(api) }
                val outcome = select {
                    receiver.onAwait { it }
                    pusher.onAwait { it }
                }
                receiver.cancel()
                pusher.cancel()
                outcome
            }
        } finally {
            withContext(NonCancellable) { stream.close() }
        }
    }

    /** Pulls every page after the cursor. Returns null when done, or why it stopped. */
    private suspend fun pull(api: LinqApi): Outcome? {
        cursor = settings.loadSyncCursor()
        var initialSync = cursor == 0L
        while (true) {
            val page = when (val result = api.items(cursor, pageSize)) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> return failureOutcome(result.apiErrorOrNull(), wasConnected = false)
            }
            if (page.latestSeq < cursor) {
                logger.info(TAG, "Laptop sequence is behind the cursor, pulling everything again")
                advanceCursor(0, force = true)
                initialSync = true
                continue
            }
            val inserted = page.items.mapNotNull { applyRemote(it) }
            if (!initialSync) announce(inserted)
            page.items.lastOrNull()?.syncSeq?.let { advanceCursor(it) }
            if (!page.hasMore) return null
        }
    }

    private suspend fun receiveEvents(stream: EventStream): Outcome {
        while (true) {
            when (val event = stream.receive() ?: return Outcome.Lost(wasConnected = true)) {
                is WsEvent.ItemCreated -> {
                    announce(listOfNotNull(applyRemote(event.item)))
                    event.item.syncSeq?.let { advanceCursor(it) }
                }
                is WsEvent.ItemDeleted -> {
                    repository.applyRemote(tombstoneOf(event))
                    advanceCursor(event.syncSeq)
                }
                WsEvent.Pong -> Unit
            }
        }
    }

    /** Pushes pending items one at a time whenever the pending list changes. Returns only when it must stop. */
    private suspend fun pushPending(api: LinqApi): Outcome =
        repository.observePending()
            .conflate()
            .map { pending -> pending.firstNotNullOfOrNull { push(api, it) } }
            .filterNotNull()
            .first()

    /** Sends one pending item. Returns null when the item is done (or skipped), or why pushing must stop. */
    private suspend fun push(api: LinqApi, item: Item): Outcome? = when {
        item.isDeleted && item.syncSeq == null -> {
            repository.markSynced(item.id)
            null
        }
        item.isDeleted -> when (val result = api.deleteItem(item.id)) {
            is AppResult.Success -> {
                repository.applyRemote(item.copy(syncSeq = result.value.syncSeq))
                null
            }
            is AppResult.Failure -> handlePushFailure(item, result.apiErrorOrNull())
        }
        item.type == ItemType.TEXT || item.type == ItemType.LINK -> {
            val request = PostItemRequest(item.id, item.createdAt, item.type.name, item.text.orEmpty())
            when (val result = api.postItem(request)) {
                is AppResult.Success -> {
                    repository.acknowledge(item.id, result.value.syncSeq)
                    null
                }
                is AppResult.Failure -> handlePushFailure(item, result.apiErrorOrNull())
            }
        }
        else -> null
    }

    private suspend fun handlePushFailure(item: Item, error: ApiError?): Outcome? {
        val code = (error as? ApiError.Server)?.code
        return when {
            error == ApiError.Unauthorized -> Outcome.Revoked
            item.isDeleted && code == ErrorCodes.NOT_FOUND -> {
                repository.markSynced(item.id)
                null
            }
            code in permanentErrors -> {
                logger.info(TAG, "Item id=${item.id} rejected by the laptop: $code")
                repository.markFailed(item.id)
                null
            }
            else -> Outcome.Lost(wasConnected = true)
        }
    }

    /** Applies one remote item. Returns it if it was a new live item from the laptop, else null. */
    private suspend fun applyRemote(dto: ItemDto): Item? {
        val item = dto.toItemOrNull() ?: return null
        if (!item.isDeleted && item.type != ItemType.TEXT && item.type != ItemType.LINK) return null
        val result = repository.applyRemote(item)
        return item.takeIf { result == ApplyResult.INSERTED && !it.isDeleted && it.source == DeviceSource.LAPTOP }
    }

    private fun announce(items: List<Item>) {
        if (items.isNotEmpty()) mutableIncoming.tryEmit(IncomingBatch(items))
    }

    private suspend fun advanceCursor(seq: Long, force: Boolean = false) {
        if (!force && seq <= cursor) return
        cursor = seq
        settings.setLastSyncCursor(seq)
    }

    private fun failureOutcome(error: ApiError?, wasConnected: Boolean): Outcome =
        if (error == ApiError.Unauthorized) Outcome.Revoked else Outcome.Lost(wasConnected)

    /** A tombstone for an event, with placeholder fields in case the phone never had the item. */
    private fun tombstoneOf(event: WsEvent.ItemDeleted) = Item(
        id = event.id,
        createdAt = event.deletedAt,
        source = DeviceSource.LAPTOP,
        type = ItemType.TEXT,
        syncStatus = SyncStatus.SYNCED,
        syncSeq = event.syncSeq,
        deletedAt = event.deletedAt,
    )

    companion object {
        const val PAGE_SIZE = 200
        private const val INCOMING_BUFFER = 32
        private const val TAG = "Sync"
        private val permanentErrors = setOf(
            ErrorCodes.BAD_REQUEST,
            ErrorCodes.UNSUPPORTED_TYPE,
            ErrorCodes.PAYLOAD_TOO_LARGE,
        )
    }
}
