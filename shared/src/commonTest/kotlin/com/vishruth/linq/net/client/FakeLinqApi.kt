package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.WsEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.io.Source
import kotlinx.io.readByteArray

/** Scriptable [LinqApi]. Each call returns the matching `next...` value and is recorded. */
class FakeLinqApi : LinqApi {
    var nextHealth: AppResult<HealthResponse> = AppResult.Success(HealthResponse(version = "0.1.0", deviceName = "LAPTOP"))
    var nextPair: AppResult<PairResponse> = AppResult.Success(PairResponse("token-1", "LAPTOP"))
    var nextMe: AppResult<MeResponse> = AppResult.Success(MeResponse("LAPTOP", "phone"))
    var nextUnpair: AppResult<Unit> = AppResult.Success(Unit)
    var nextItems: AppResult<ItemsPage> = AppResult.Success(ItemsPage(emptyList(), latestSeq = 0, hasMore = false))
    var nextPost: (PostItemRequest) -> AppResult<PostItemResponse> = { AppResult.Success(PostItemResponse(it.id, 1)) }
    var nextDelete: (String) -> AppResult<PostItemResponse> = { AppResult.Success(PostItemResponse(it, 1)) }

    /** When null, [openEvents] opens a new [FakeEventStream]; otherwise it fails with this result. */
    var openFailure: AppResult.Failure? = null

    /** Time source for [openTimes]; tests pass the virtual clock. */
    var now: () -> Long = { 0L }
    val openTimes = mutableListOf<Long>()

    val calls = mutableListOf<String>()
    val streams = mutableListOf<FakeEventStream>()
    var lastPair: Triple<String, String, String>? = null

    override suspend fun health(): AppResult<HealthResponse> = nextHealth.also { calls += "health" }

    /** Not the paired laptop by default, so the port scan of other tests never moves the pairing. */
    var nextVerify: VerifyResult = VerifyResult.WrongServer

    override suspend fun verifyServer(deviceId: String, token: String): VerifyResult = nextVerify.also { calls += "verify" }

    override suspend fun pair(pin: String, deviceId: String, deviceName: String): AppResult<PairResponse> {
        calls += "pair"
        lastPair = Triple(pin, deviceId, deviceName)
        return nextPair
    }

    override suspend fun me(): AppResult<MeResponse> = nextMe.also { calls += "me" }

    override suspend fun unpair(): AppResult<Unit> = nextUnpair.also { calls += "unpair" }

    override suspend fun items(afterSeq: Long, limit: Int): AppResult<ItemsPage> = nextItems.also { calls += "items:$afterSeq" }

    override suspend fun postItem(request: PostItemRequest): AppResult<PostItemResponse> {
        calls += "post:${request.id}"
        return nextPost(request)
    }

    override suspend fun deleteItem(id: String): AppResult<PostItemResponse> {
        calls += "delete:$id"
        return nextDelete(id)
    }

    /** Bytes served by [downloadFile], by item id. */
    val downloads = mutableMapOf<String, ByteArray>()
    var nextUpload: (String) -> AppResult<PostItemResponse> = { AppResult.Success(PostItemResponse(it, 1)) }
    val uploaded = mutableMapOf<String, ByteArray>()

    override suspend fun uploadFile(
        id: String,
        size: Long,
        open: suspend () -> Source?,
        onProgress: (bytesSent: Long) -> Unit,
    ): AppResult<PostItemResponse> {
        calls += "upload:$id"
        val bytes = open()?.use { it.readByteArray() } ?: return AppResult.Failure(ApiError.Unknown)
        uploaded[id] = bytes
        onProgress(bytes.size.toLong())
        return nextUpload(id)
    }

    override suspend fun downloadFile(
        id: String,
        onProgress: (bytesReceived: Long, totalBytes: Long?) -> Unit,
        write: suspend (bytes: ByteArray, length: Int) -> Unit,
    ): AppResult<DownloadedFile> {
        calls += "download:$id"
        val bytes = downloads[id] ?: return AppResult.Failure(ApiError.Server("not_found"))
        write(bytes, bytes.size)
        onProgress(bytes.size.toLong(), bytes.size.toLong())
        return AppResult.Success(DownloadedFile(null, bytes.size.toLong()))
    }

    override suspend fun openEvents(deviceName: String?): AppResult<EventStream> {
        calls += "open"
        openTimes += now()
        openFailure?.let { return it }
        return AppResult.Success(FakeEventStream().also { streams += it })
    }
}

/** An [EventStream] fed by the test. [disconnect] makes [receive] return null. */
class FakeEventStream : EventStream {
    private val events = Channel<WsEvent?>(Channel.UNLIMITED)
    var closed = false
        private set

    fun emit(event: WsEvent) {
        events.trySend(event)
    }

    fun disconnect() {
        events.trySend(null)
    }

    override suspend fun receive(): WsEvent? = if (closed) null else events.receive()

    override suspend fun close() {
        closed = true
        events.trySend(null)
    }
}

/** A [LinqApiFactory] that always returns [api] and records the addresses and tokens it was asked for. */
class FakeLinqApiFactory(val api: FakeLinqApi = FakeLinqApi()) : LinqApiFactory {
    val created = mutableListOf<Pair<ServerAddress, String?>>()

    override fun create(address: ServerAddress, token: String?): LinqApi {
        created += address to token
        return api
    }
}
