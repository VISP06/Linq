package com.vishruth.linq.net.client

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.ApplyResult
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.data.SyncSettings
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.net.ConnectionStatus
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ItemDto
import com.vishruth.linq.net.PhoneReconnect
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.SyncedTypes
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
import kotlinx.coroutines.flow.asStateFlow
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * [incoming] emits the laptop's items that were really new on the phone (not echoes or duplicates): TEXT/LINK
 * one batch per pull page or live event, IMAGE/FILE one by one once their bytes are READY. The first pull from cursor 0 (a fresh pairing) emits nothing, so
 * pairing does not flood the phone with notifications for old items.
 */
class SyncEngine(
    private val pairing: PairingRepository,
    private val apiFactory: LinqApiFactory,
    private val repository: ItemRepository,
    private val settings: SyncSettings,
    private val fileStore: FileStore,
    private val tracker: TransferTracker,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val backoff: BackoffPolicy = BackoffPolicy(),
    private val pageSize: Int = PAGE_SIZE,
    private val finder: LaptopFinder = LaptopFinder(apiFactory, PortScanner(apiFactory), discovery = null),
    private val monotonicMillis: () -> Long = monotonicClock(),
    private val discoveryAfterMillis: Long = DISCOVERY_AFTER_MILLIS,
    private val discoveryIntervalMillis: Long = DISCOVERY_INTERVAL_MILLIS,
) : ConnectionStatus, AppService, PhoneReconnect {
    private enum class Phase { UNPAIRED, SEARCHING, CONNECTED, OFFLINE }

    private sealed interface Outcome {
        data object Revoked : Outcome

        /** The session ended; [error] is why it could not start (null when an open connection dropped). */
        data class Lost(val wasConnected: Boolean, val error: ApiError? = null) : Outcome

        /** The phone changed networks ([lost] = no network at all): the session was closed on purpose. */
        data class NetworkReset(val lost: Boolean) : Outcome
    }

    private val resets = Channel<Boolean>(Channel.CONFLATED)
    private val mutableLastError = MutableStateFlow<ConnectionError?>(ConnectionError.NOT_PAIRED)

    /** Why the phone is not connected right now, for Settings; null while connected or still trying the first time. */
    override val lastError: StateFlow<ConnectionError?> = mutableLastError.asStateFlow()

    @Volatile
    private var discoveryRequested = false

    private val phase = MutableStateFlow(Phase.UNPAIRED)
    private val kicks = Channel<Unit>(Channel.CONFLATED)
    private val mutableIncoming = MutableSharedFlow<IncomingBatch>(extraBufferCapacity = INCOMING_BUFFER)
    val incoming: SharedFlow<IncomingBatch> = mutableIncoming.asSharedFlow()
    private var job: Job? = null
    private var cursor = 0L

    /** Files pulled during an initial sync: downloaded, but never announced (no notification flood). */
    private val silentDownloads = mutableSetOf<String>()
    private val silentLock = Mutex()
    private val transfers = FileTransfers(repository, fileStore, tracker, logger) { item ->
        val silent = silentLock.withLock { silentDownloads.remove(item.id) }
        if (!silent && item.source == DeviceSource.LAPTOP) announce(listOf(item))
    }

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

    /**
     * The phone moved to another network (new Wi-Fi, mobile data): close the current socket (it belongs to the
     * old network), reset the backoff and reconnect at once. The pending queue is untouched.
     */
    fun networkChanged() {
        resets.trySend(false)
    }

    /** The phone has no network at all: show Offline right away instead of waiting for a ping timeout. */
    fun networkLost() {
        resets.trySend(true)
    }

    /** "Find my laptop again": run discovery on the next attempt (now), even if it ran recently. */
    override fun findLaptopNow() {
        discoveryRequested = true
        kick()
    }

    override suspend fun start() {
        if (job != null) return
        job = scope.launch {
            pairing.pairingState
                .map { (it as? PairingState.Paired)?.info }
                .distinctUntilChanged()
                .collectLatest { info ->
                    if (info == null) {
                        phase.value = Phase.UNPAIRED
                        mutableLastError.value = ConnectionError.NOT_PAIRED
                    } else {
                        runWhilePaired(info)
                    }
                }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
        phase.value = Phase.UNPAIRED
    }

    /**
     * Reconnect order after a failure: 1) the saved host and port (the next loop); 2) when the saved host does not
     * answer, the port scan on it; 3) once offline for [discoveryAfterMillis] (and at most every
     * [discoveryIntervalMillis], or on [findLaptopNow]), discovery. A new address is only used after `/verify`, and
     * it is saved through [PairingRepository.updateAddress], which restarts this loop with the new pairing.
     */
    private suspend fun runWhilePaired(info: PairingInfo) {
        val api = apiFactory.create(ServerAddress(info.host, info.port), info.token)
        var attempt = 0
        var offlineSince: Long? = null
        var lastDiscovery: Long? = null
        phase.value = Phase.SEARCHING
        mutableLastError.value = null
        while (true) {
            kicks.tryReceive()
            resets.tryReceive()
            val outcome = sessionOrReset(api)
            when (outcome) {
                Outcome.Revoked -> {
                    phase.value = Phase.UNPAIRED
                    mutableLastError.value = ConnectionError.NOT_PAIRED
                    pairing.onRevoked(info.token)
                    return
                }
                is Outcome.NetworkReset -> {
                    attempt = 0
                    phase.value = Phase.OFFLINE
                    if (outcome.lost) {
                        mutableLastError.value = ConnectionError.NETWORK_LOST
                        offlineSince = offlineSince ?: monotonicMillis()
                        waitForRetry(backoff.delayMillis(attempt++))
                    }
                    continue
                }
                is Outcome.Lost -> {
                    if (outcome.wasConnected) {
                        attempt = 0
                        offlineSince = null
                    }
                    phase.value = Phase.OFFLINE
                    val now = monotonicMillis()
                    val since = offlineSince ?: now.also { offlineSince = it }
                    if (outcome.error in SAVED_HOST_DOWN) {
                        val wantsDiscovery = finder.canDiscover && (
                            discoveryRequested ||
                                (now - since >= discoveryAfterMillis && lastDiscovery.olderThan(now, discoveryIntervalMillis))
                            )
                        val found = findElsewhere(info, wantsDiscovery)
                        if (wantsDiscovery) {
                            discoveryRequested = false
                            lastDiscovery = monotonicMillis()
                        }
                        if (found.info != null && pairing.updateAddress(found.info)) return
                        mutableLastError.value = if (found.sawWrongServer) ConnectionError.WRONG_SERVER else ConnectionError.HOST_UNREACHABLE
                    } else if (!outcome.wasConnected) {
                        mutableLastError.value = ConnectionError.HOST_UNREACHABLE
                    }
                }
            }
            if (waitForRetry(backoff.delayMillis(attempt++))) attempt = 0
        }
    }

    /** Runs one session, or ends it early when the network changes. */
    private suspend fun sessionOrReset(api: LinqApi): Outcome = coroutineScope {
        val running = async { session(api) }
        select {
            running.onAwait { it }
            resets.onReceive { lost ->
                running.cancel()
                logger.info(TAG, if (lost) "Network lost" else "Network changed, reconnecting")
                Outcome.NetworkReset(lost)
            }
        }
    }

    /** Waits up to [delayMillis] for a kick or a network change. Returns true when the network changed. */
    private suspend fun waitForRetry(delayMillis: Long): Boolean =
        withTimeoutOrNull(delayMillis) {
            select {
                kicks.onReceive { false }
                resets.onReceive { lost -> !lost }
            }
        } ?: false

    /** The port scan on the saved host, then (when [withDiscovery]) mDNS. */
    private suspend fun findElsewhere(info: PairingInfo, withDiscovery: Boolean): FindResult {
        val deviceId = settings.loadDeviceId()
        finder.scanPorts(info, deviceId)?.let { return FindResult(it) }
        if (!withDiscovery) return FindResult(null)
        phase.value = Phase.SEARCHING
        val found = finder.discover(info, deviceId)
        phase.value = Phase.OFFLINE
        return found
    }

    private fun Long?.olderThan(now: Long, intervalMillis: Long): Boolean = this == null || now - this >= intervalMillis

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
                val downloads = DownloadQueue()
                repository.getMissingFiles().forEach { downloads.offer(it.id) }
                val tasks = buildList {
                    add(async { receiveEvents(stream, downloads) })
                    add(async { pushPending(api) })
                    add(async { pushFiles(api) })
                    repeat(MAX_PARALLEL_DOWNLOADS) { add(async { downloadFiles(api, downloads) }) }
                }
                val canceller = launch { repository.deletedIds.collect { transfers.cancel(it) } }
                val outcome = select { tasks.forEach { task -> task.onAwait { it } } }
                tasks.forEach { it.cancel() }
                canceller.cancel()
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
            if (initialSync) {
                silentLock.withLock { silentDownloads += inserted.filter { it.isFile }.map { it.id } }
            } else {
                announce(inserted.filter { !it.isFile && it.source == DeviceSource.LAPTOP })
            }
            page.items.lastOrNull()?.syncSeq?.let { advanceCursor(it) }
            if (!page.hasMore) return null
        }
    }

    private suspend fun receiveEvents(stream: EventStream, downloads: DownloadQueue): Outcome {
        while (true) {
            when (val event = stream.receive() ?: return Outcome.Lost(wasConnected = true)) {
                is WsEvent.ItemCreated -> {
                    val inserted = applyRemote(event.item)
                    when {
                        inserted == null -> Unit
                        inserted.isFile -> downloads.offer(inserted.id)
                        inserted.source == DeviceSource.LAPTOP -> announce(listOf(inserted))
                    }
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

    /** Uploads pending IMAGE and FILE items one at a time, beside the text pusher, so a big upload never delays text. */
    private suspend fun pushFiles(api: LinqApi): Outcome =
        repository.observePending()
            .conflate()
            .map { pending ->
                pending.filter { transfers.needsUpload(it) && it.type in SyncedTypes.FILE_TYPES }
                    .firstNotNullOfOrNull { candidate ->
                        // The list can be stale (conflated): an item may have failed or been sent meanwhile.
                        val current = repository.get(candidate.id)
                            ?.takeIf { it.syncStatus == SyncStatus.PENDING && transfers.needsUpload(it) }
                        current?.let { transfers.upload(api, it).toOutcome() }
                    }
            }
            .filterNotNull()
            .first()

    /** Downloads queued MISSING files until the connection must end. Several of these run in parallel. */
    private suspend fun downloadFiles(api: LinqApi, downloads: DownloadQueue): Outcome {
        while (true) {
            val item = repository.get(downloads.take())
                ?.takeIf { !it.isDeleted && it.fileStatus == FileStatus.MISSING }
                ?: continue
            transfers.download(api, item).toOutcome()?.let { return it }
        }
    }

    private fun FileTransfers.Result.toOutcome(): Outcome? = when (this) {
        FileTransfers.Result.DONE -> null
        FileTransfers.Result.REVOKED -> Outcome.Revoked
        FileTransfers.Result.NETWORK_LOST -> Outcome.Lost(wasConnected = true)
    }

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
            val request = PostItemRequest(item.id, item.createdAt, item.type.name, text = item.text.orEmpty())
            when (val result = api.postItem(request)) {
                is AppResult.Success -> {
                    result.value.syncSeq?.let { repository.acknowledge(item.id, it) }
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
            code in FileTransfers.PERMANENT_ERRORS -> {
                logger.info(TAG, "Item id=${item.id} rejected by the laptop: $code")
                tracker.fail(item.id, requireNotNull(code))
                repository.markFailed(item.id)
                null
            }
            else -> Outcome.Lost(wasConnected = true)
        }
    }

    /** Applies one remote item. Returns it if it was new and live on this phone, else null. */
    private suspend fun applyRemote(dto: ItemDto): Item? {
        val item = dto.toItemOrNull() ?: return null
        if (!item.isDeleted && item.type !in SyncedTypes.ALL) return null
        val result = repository.applyRemote(item)
        return item.takeIf { result == ApplyResult.INSERTED && !it.isDeleted }
    }

    /** MISSING file ids waiting for a download worker; an id is queued at most once at a time. */
    private class DownloadQueue {
        private val channel = Channel<String>(Channel.UNLIMITED)
        private val queued = mutableSetOf<String>()
        private val lock = Mutex()

        suspend fun offer(id: String) {
            lock.withLock { if (queued.add(id)) channel.send(id) }
        }

        suspend fun take(): String {
            val id = channel.receive()
            lock.withLock { queued.remove(id) }
            return id
        }
    }

    private fun announce(items: List<Item>) {
        if (items.isNotEmpty()) mutableIncoming.tryEmit(IncomingBatch(items))
    }

    private suspend fun advanceCursor(seq: Long, force: Boolean = false) {
        if (!force && seq <= cursor) return
        cursor = seq
        settings.setLastSyncCursor(seq)
    }

    private fun failureOutcome(error: ApiError?, wasConnected: Boolean): Outcome {
        logger.info(TAG, "Sync call failed: ${error?.message ?: "unknown"}")
        return if (error == ApiError.Unauthorized) Outcome.Revoked else Outcome.Lost(wasConnected, error)
    }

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
        const val MAX_PARALLEL_DOWNLOADS = 2
        const val DISCOVERY_AFTER_MILLIS = 10_000L
        const val DISCOVERY_INTERVAL_MILLIS = 120_000L
        private val SAVED_HOST_DOWN = setOf<ApiError>(ApiError.Unreachable, ApiError.Timeout, ApiError.NotLinq)
        private const val INCOMING_BUFFER = 32
        private const val TAG = "Sync"
    }
}
