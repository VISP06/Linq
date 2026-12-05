package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class LinqApiClientTest {
    private val address = ServerAddress("192.168.1.5", 48721)
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        token: String? = "secret-token",
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): LinqApiClient {
        val engine = MockEngine { request ->
            requests += request
            handler(request)
        }
        return LinqApiClient(address, linqHttpClient(engine), token?.let { value -> { value } })
    }

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK, extra: List<Pair<String, String>> = emptyList()) =
        respond(body, status, headersOf(*(listOf(HttpHeaders.ContentType to "application/json") + extra).map { it.first to listOf(it.second) }.toTypedArray()))

    private fun <T> AppResult<T>.error(): ApiError = assertIs<ApiError>(assertIs<AppResult.Failure>(this).error)

    @Test
    fun healthSucceedsForALinqServer() = runTest {
        val api = client { json("""{"app":"linq","version":"0.1.0","deviceName":"LAPTOP-1","extra":true}""") }
        val result = assertIs<AppResult.Success<HealthResponse>>(api.health())
        assertEquals("LAPTOP-1", result.value.deviceName)
        assertEquals("http://192.168.1.5:48721/api/v1/health", requests.single().url.toString())
        assertNull(requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun healthDetectsSomethingThatIsNotLinq() = runTest {
        assertEquals(ApiError.NotLinq, client { json("""{"app":"other","version":"1","deviceName":"x"}""") }.health().error())
        assertEquals(ApiError.NotLinq, client { respond("<html>router</html>", HttpStatusCode.OK) }.health().error())
        assertEquals(ApiError.NotLinq, client { respond("Not Found", HttpStatusCode.NotFound) }.health().error())
        assertEquals(ApiError.NotLinq, client { json("{not json") }.health().error())
    }

    @Test
    fun pairSendsTheRequestAndReturnsTheToken() = runTest {
        val api = client(token = null) { json("""{"token":"abc","serverDeviceName":"LAPTOP"}""") }
        val result = assertIs<AppResult.Success<PairResponse>>(api.pair("123456", "phone-1", "Pixel"))
        assertEquals(PairResponse("abc", "LAPTOP"), result.value)
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/v1/pair", request.url.encodedPath)
        val body = (request.body as TextContent).text
        assertTrue(body.contains("\"pin\":\"123456\"") && body.contains("\"deviceId\":\"phone-1\""), body)
    }

    @Test
    fun meSendsTheBearerToken() = runTest {
        val api = client { json("""{"serverDeviceName":"LAPTOP","deviceId":"phone-1"}""") }
        assertEquals(MeResponse("LAPTOP", "phone-1"), assertIs<AppResult.Success<MeResponse>>(api.me()).value)
        assertEquals("Bearer secret-token", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun unpairCallsDeleteWithTheToken() = runTest {
        val api = client { respond("", HttpStatusCode.NoContent) }
        assertIs<AppResult.Success<Unit>>(api.unpair())
        assertEquals(HttpMethod.Delete, requests.single().method)
        assertEquals("Bearer secret-token", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun mapsEveryServerErrorCode() = runTest {
        val cases = listOf(
            Triple(HttpStatusCode.Forbidden, """{"error":"wrong_pin"}""", ApiError.WrongPin),
            Triple(HttpStatusCode.Gone, """{"error":"pin_expired"}""", ApiError.PinExpired),
            Triple(HttpStatusCode.TooManyRequests, """{"error":"locked_out","retryAfterSeconds":42}""", ApiError.LockedOut(42)),
            Triple(HttpStatusCode.TooManyRequests, """{"error":"rate_limited","retryAfterSeconds":7}""", ApiError.RateLimited(7)),
            Triple(HttpStatusCode.Unauthorized, """{"error":"unauthorized"}""", ApiError.Unauthorized),
            Triple(HttpStatusCode.Forbidden, """{"error":"forbidden_network"}""", ApiError.Server("forbidden_network")),
            Triple(HttpStatusCode.PayloadTooLarge, """{"error":"payload_too_large"}""", ApiError.Server("payload_too_large")),
            Triple(HttpStatusCode.BadRequest, """{"error":"bad_request"}""", ApiError.Server("bad_request")),
            Triple(HttpStatusCode.InternalServerError, """{"error":"internal_error"}""", ApiError.Server("internal_error")),
        )
        for ((status, body, expected) in cases) {
            assertEquals(expected, client { json(body, status) }.pair("123456", "d", "n").error(), body)
        }
    }

    @Test
    fun lockoutFallsBackToTheRetryAfterHeader() = runTest {
        val api = client { json("""{"error":"locked_out"}""", HttpStatusCode.TooManyRequests, listOf(HttpHeaders.RetryAfter to "33")) }
        assertEquals(ApiError.LockedOut(33), api.pair("123456", "d", "n").error())
    }

    @Test
    fun plain401WithoutABodyIsUnauthorized() = runTest {
        assertEquals(ApiError.Unauthorized, client { respond("", HttpStatusCode.Unauthorized) }.me().error())
    }

    @Test
    fun errorWithoutAJsonBodyIsNotLinq() = runTest {
        assertEquals(ApiError.NotLinq, client { respond("<html>", HttpStatusCode.BadGateway) }.me().error())
    }

    @Test
    fun malformedSuccessBodyIsUnknown() = runTest {
        assertEquals(ApiError.Unknown, client { json("""{"token":""") }.pair("123456", "d", "n").error())
        assertEquals(ApiError.Unknown, client { json("""{"unexpected":1}""") }.me().error())
    }

    @Test
    fun connectionFailureIsUnreachable() = runTest {
        assertEquals(ApiError.Unreachable, client { throw IOException("Connection refused") }.health().error())
        assertEquals(ApiError.Unreachable, client { throw IOException("No route to host") }.me().error())
    }

    @Test
    fun timeoutsAreTimeout() = runTest {
        assertEquals(ApiError.Timeout, client { throw ConnectTimeoutException("connect") }.health().error())
        assertEquals(ApiError.Timeout, client { throw SocketTimeoutException("read") }.me().error())
        assertEquals(ApiError.Timeout, client { throw HttpRequestTimeoutException("url", 8_000) }.pair("123456", "d", "n").error())
    }

    @Test
    fun otherExceptionsAreUnknown() = runTest {
        assertEquals(ApiError.Unknown, client { throw IllegalStateException("boom") }.me().error())
    }

    @Test
    fun apiErrorsAreSafeToLog() {
        assertEquals("locked_out", ApiError.LockedOut(5).message)
        assertEquals("unauthorized", ApiError.Unauthorized.message)
    }
}
