package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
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
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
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

    private companion object {
        const val DEFAULT_LOCKOUT_SECONDS = 60
    }
}
