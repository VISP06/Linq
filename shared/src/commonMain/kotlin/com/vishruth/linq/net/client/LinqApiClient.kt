package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.constantTimeEquals
import com.vishruth.linq.core.secureRandomBytes
import com.vishruth.linq.data.FileTooLargeException
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairRequest
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.ServerProof
import com.vishruth.linq.net.VerifyResponse
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.Source
import kotlinx.io.IOException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException

/**
 * Ktor-based [LinqApi]. JSON is encoded and decoded here, so any [HttpClient] works (tests pass a MockEngine
 * client or the `testApplication` client). Nothing is logged: no tokens, PINs or bodies.
 */
class LinqApiClient(
    private val address: ServerAddress,
    private val httpClient: HttpClient,
    private val tokenProvider: (suspend () -> String?)? = null,
) : LinqApi {
    override suspend fun health(): AppResult<HealthResponse> = call(onUnparsable = ApiError.NotLinq) {
        val response = httpClient.get(url(ApiPaths.HEALTH))
        if (!response.status.isSuccess()) return@call failure(ApiError.NotLinq)
        val body = decode(response, HealthResponse.serializer()) ?: return@call failure(ApiError.NotLinq)
        if (body.app != HealthResponse.APP_ID) failure(ApiError.NotLinq) else AppResult.Success(body)
    }

    override suspend fun pair(pin: String, deviceId: String, deviceName: String): AppResult<PairResponse> = call {
        val body = ApiJson.json.encodeToString(PairRequest.serializer(), PairRequest(pin, deviceId, deviceName))
        val response = httpClient.post(url(ApiPaths.PAIR)) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        parse(response, PairResponse.serializer())
    }

    override suspend fun verifyServer(deviceId: String, token: String): VerifyResult {
        val nonce = secureRandomBytes(ServerProof.MAX_NONCE_BYTES)
        val answer = call {
            val response = httpClient.get(url(ApiPaths.VERIFY)) {
                parameter(ApiPaths.PARAM_NONCE, ServerProof.encode(nonce))
                header(ApiPaths.HEADER_DEVICE_ID, deviceId)
            }
            parse(response, VerifyResponse.serializer())
        }
        return when (answer) {
            is AppResult.Success -> {
                val proof = ServerProof.decode(answer.value.proof)
                val expected = ServerProof.proof(ServerProof.tokenHash(token), nonce)
                if (proof != null && constantTimeEquals(proof, expected)) VerifyResult.Verified else VerifyResult.WrongServer
            }
            is AppResult.Failure -> when (answer.error) {
                ApiError.Unreachable, ApiError.Timeout, is ApiError.RateLimited -> VerifyResult.Unreachable
                else -> VerifyResult.WrongServer
            }
        }
    }

    override suspend fun me(): AppResult<MeResponse> = call {
        parse(httpClient.get(url(ApiPaths.ME)) { authorize() }, MeResponse.serializer())
    }

    override suspend fun unpair(): AppResult<Unit> = call {
        val response = httpClient.delete(url(ApiPaths.PAIR)) { authorize() }
        if (response.status.isSuccess()) AppResult.Success(Unit) else failure(errorOf(response))
    }

    override suspend fun items(afterSeq: Long, limit: Int): AppResult<ItemsPage> = call {
        val response = httpClient.get(url(ApiPaths.ITEMS)) {
            authorize()
            parameter(ApiPaths.PARAM_AFTER_SEQ, afterSeq)
            parameter(ApiPaths.PARAM_LIMIT, limit)
        }
        parse(response, ItemsPage.serializer())
    }

    override suspend fun postItem(request: PostItemRequest): AppResult<PostItemResponse> = call {
        val response = httpClient.post(url(ApiPaths.ITEMS)) {
            authorize()
            contentType(ContentType.Application.Json)
            setBody(ApiJson.json.encodeToString(PostItemRequest.serializer(), request))
        }
        parse(response, PostItemResponse.serializer())
    }

    override suspend fun deleteItem(id: String): AppResult<PostItemResponse> = call {
        parse(httpClient.delete(url(ApiPaths.item(id))) { authorize() }, PostItemResponse.serializer())
    }

    override suspend fun uploadFile(
        id: String,
        size: Long,
        open: suspend () -> Source?,
        onProgress: (bytesSent: Long) -> Unit,
    ): AppResult<PostItemResponse> = call {
        val source = open() ?: return@call failure(ApiError.Unknown)
        val response = httpClient.put(url(ApiPaths.itemFile(id))) {
            authorize()
            fileTimeouts()
            setBody(SourceBody(source, size, onProgress))
        }
        parse(response, PostItemResponse.serializer())
    }

    override suspend fun downloadFile(
        id: String,
        onProgress: (bytesReceived: Long, totalBytes: Long?) -> Unit,
        write: suspend (bytes: ByteArray, length: Int) -> Unit,
    ): AppResult<DownloadedFile> = call {
        httpClient.prepareGet(url(ApiPaths.itemFile(id))) {
            authorize()
            fileTimeouts()
        }.execute { response ->
            if (!response.status.isSuccess()) return@execute failure(errorOf(response))
            val total = response.contentLength()
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(CHUNK_BYTES)
            var received = 0L
            while (true) {
                val read = channel.readAvailable(buffer, 0, buffer.size)
                if (read == -1) break
                if (read == 0) continue
                write(buffer, read)
                received += read
                onProgress(received, total)
            }
            if (total != null && received != total) {
                failure(ApiError.Unreachable)
            } else {
                AppResult.Success(DownloadedFile(response.contentType()?.withoutParameters()?.toString(), received))
            }
        }
    }

    /** No total timeout for file transfers, only connect and idle limits (when the client has HttpTimeout). */
    private fun HttpRequestBuilder.fileTimeouts() {
        if (httpClient.pluginOrNull(HttpTimeout) == null) return
        timeout {
            connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
            socketTimeoutMillis = FILE_SOCKET_TIMEOUT_MILLIS
            requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
        }
    }

    /**
     * Opens `WS /ws`. A refused upgrade does not tell why, so the client then asks `/me`: a 401 there becomes
     * [ApiError.Unauthorized], anything else [ApiError.Unreachable] or the `/me` error.
     */
    override suspend fun openEvents(deviceName: String?): AppResult<EventStream> {
        val token = tokenProvider?.invoke()
        val opened = call {
            val session = httpClient.webSocketSession(address.baseUrl.replaceFirst("http://", "ws://") + ApiPaths.WS) {
                token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                deviceName?.let { header(ApiPaths.HEADER_DEVICE_NAME, it) }
            }
            AppResult.Success(WebSocketEventStream(session))
        }
        if (opened is AppResult.Success) return opened
        return when (val check = me()) {
            is AppResult.Success -> AppResult.Failure(ApiError.Unreachable)
            is AppResult.Failure -> check
        }
    }

    private fun url(path: String) = address.baseUrl + path

    private suspend fun HttpRequestBuilder.authorize() {
        tokenProvider?.invoke()?.let { header(HttpHeaders.Authorization, "Bearer $it") }
    }

    private suspend fun <T> parse(response: HttpResponse, serializer: DeserializationStrategy<T>): AppResult<T> {
        if (!response.status.isSuccess()) return failure(errorOf(response))
        return decode(response, serializer)?.let { AppResult.Success(it) } ?: failure(ApiError.Unknown)
    }

    private suspend fun <T> decode(response: HttpResponse, serializer: DeserializationStrategy<T>): T? = try {
        ApiJson.json.decodeFromString(serializer, response.bodyAsText())
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private suspend fun errorOf(response: HttpResponse): ApiError {
        val body = decode(response, ErrorResponse.serializer())
        val retryAfter = body?.retryAfterSeconds ?: response.headers[HttpHeaders.RetryAfter]?.toIntOrNull()
        return when (body?.error) {
            ErrorCodes.WRONG_PIN -> ApiError.WrongPin
            ErrorCodes.PIN_EXPIRED -> ApiError.PinExpired
            ErrorCodes.LOCKED_OUT -> ApiError.LockedOut(retryAfter ?: DEFAULT_LOCKOUT_SECONDS)
            ErrorCodes.UNAUTHORIZED -> ApiError.Unauthorized
            ErrorCodes.RATE_LIMITED -> ApiError.RateLimited(retryAfter)
            null -> if (response.status == HttpStatusCode.Unauthorized) ApiError.Unauthorized else ApiError.NotLinq
            else -> ApiError.Server(body.error)
        }
    }

    private inline fun <T> call(onUnparsable: ApiError = ApiError.Unknown, block: () -> AppResult<T>): AppResult<T> =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: FileTooLargeException) {
            failure(ApiError.Server(ErrorCodes.FILE_TOO_LARGE))
        } catch (_: HttpRequestTimeoutException) {
            failure(ApiError.Timeout)
        } catch (_: ConnectTimeoutException) {
            failure(ApiError.Timeout)
        } catch (_: SocketTimeoutException) {
            failure(ApiError.Timeout)
        } catch (_: IOException) {
            failure(ApiError.Unreachable)
        } catch (_: SerializationException) {
            failure(onUnparsable)
        } catch (_: Exception) {
            failure(ApiError.Unknown)
        }

    private fun failure(error: ApiError): AppResult.Failure = AppResult.Failure(error)

    /** A request body streamed from [source] in chunks, closing it at the end. */
    private class SourceBody(
        private val source: Source,
        override val contentLength: Long,
        private val onProgress: (Long) -> Unit,
    ) : OutgoingContent.WriteChannelContent() {
        override val contentType: ContentType = ContentType.Application.OctetStream

        override suspend fun writeTo(channel: ByteWriteChannel) {
            val buffer = ByteArray(CHUNK_BYTES)
            var sent = 0L
            try {
                while (true) {
                    val read = withContext(Dispatchers.IO) { source.readAtMostTo(buffer, 0, buffer.size) }
                    if (read == -1) break
                    channel.writeFully(buffer, 0, read)
                    sent += read
                    onProgress(sent)
                }
            } finally {
                source.close()
            }
        }
    }

    private companion object {
        const val DEFAULT_LOCKOUT_SECONDS = 60
        const val CHUNK_BYTES = 64 * 1024
    }
}
