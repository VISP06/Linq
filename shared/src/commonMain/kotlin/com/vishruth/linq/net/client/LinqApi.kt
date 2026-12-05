package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.WsEvent
import kotlinx.io.Source

/** The laptop's HTTP API as seen by the phone. Failures carry an [ApiError]. */
interface LinqApi {
    suspend fun health(): AppResult<HealthResponse>

    suspend fun pair(pin: String, deviceId: String, deviceName: String): AppResult<PairResponse>

    /**
     * Challenges the host to prove it is the laptop this phone paired with, before any token is sent to it. Only
     * the device id and a random nonce go out; [token] is used locally to check the answer.
     */
    suspend fun verifyServer(deviceId: String, token: String): VerifyResult

    suspend fun me(): AppResult<MeResponse>

    /** Revokes this phone's token on the laptop. */
    suspend fun unpair(): AppResult<Unit>

    /** Items and tombstones with `syncSeq > afterSeq`, in sequence order. */
    suspend fun items(afterSeq: Long, limit: Int): AppResult<ItemsPage>

    suspend fun postItem(request: PostItemRequest): AppResult<PostItemResponse>

    /** Tombstones the item on the laptop. An unknown id fails with `ApiError.Server("not_found")`. */
    suspend fun deleteItem(id: String): AppResult<PostItemResponse>

    /**
     * Streams [size] bytes from the source returned by [open] to `PUT /items/{id}/file`. [onProgress] gets the
     * number of bytes sent so far. File transfers have no total timeout, only a 30 s idle timeout.
     */
    suspend fun uploadFile(
        id: String,
        size: Long,
        open: suspend () -> Source?,
        onProgress: (bytesSent: Long) -> Unit,
    ): AppResult<PostItemResponse>

    /**
     * Streams `GET /items/{id}/file` chunk by chunk into [write]. A [write] that throws `FileTooLargeException`
     * ends the download with `ApiError.Server("file_too_large")`.
     */
    suspend fun downloadFile(
        id: String,
        onProgress: (bytesReceived: Long, totalBytes: Long?) -> Unit,
        write: suspend (bytes: ByteArray, length: Int) -> Unit,
    ): AppResult<DownloadedFile>

    /** Opens the event WebSocket, sending [deviceName] so the laptop shows the current name. */
    suspend fun openEvents(deviceName: String?): AppResult<EventStream>
}

/** What the server said about a downloaded file. */
data class DownloadedFile(val mimeType: String?, val sizeBytes: Long)

/** An open event WebSocket. */
interface EventStream {
    /** The next event, or null once the connection has closed (including a missed ping timeout). */
    suspend fun receive(): WsEvent?

    suspend fun close()
}

/** Creates an API client for one laptop address, with an optional bearer token. */
fun interface LinqApiFactory {
    fun create(address: ServerAddress, token: String?): LinqApi
}
