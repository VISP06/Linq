package com.vishruth.linq.net.client

import com.vishruth.linq.core.constantTimeEquals
import com.vishruth.linq.core.hmacSha256
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ServerProof
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.IOException

class VerifyAndScanTest {
    /**
     * The port scan races real (MockEngine) responses against its own timeouts, so it runs in real time: virtual
     * time would fire every timeout before the engine answers.
     */
    private fun realTime(block: suspend CoroutineScope.() -> Unit) = runTest { withContext(Dispatchers.Default) { block() } }

    private val token = "phone-token-abc"
    private val serverId = "6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c"
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    /** What a real laptop would answer to `/verify` for a device with [knownToken]. */
    private fun proofFor(request: HttpRequestData, knownToken: String): String {
        val nonce = requireNotNull(ServerProof.decode(requireNotNull(request.url.parameters[ApiPaths.PARAM_NONCE])))
        return ServerProof.encode(ServerProof.proof(ServerProof.tokenHash(knownToken), nonce))
    }

    @Test
    fun hmacMatchesTheRfc4231Vector() {
        val key = ByteArray(20) { 0x0b }
        val expected = "b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7"
        assertEquals(expected, hmacSha256(key, "Hi There".encodeToByteArray()).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') })
        assertTrue(constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1, 2)))
        assertFalse(constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1, 3)))
        assertFalse(constantTimeEquals(byteArrayOf(1), byteArrayOf(1, 2)))
        assertContentEquals(byteArrayOf(0x0a, 0xff.toByte()), ServerProof.hexToBytes("0aff"))
        assertNull(ServerProof.hexToBytes("0g"))
        assertNull(ServerProof.decode("not base64!"))
    }

    @Test
    fun verifyServerAcceptsOnlyTheRightProofAndNeverSendsTheToken() = runTest {
        val requests = mutableListOf<HttpRequestData>()
        var answerWith: (HttpRequestData) -> String = { proofFor(it, token) }
        val engine = MockEngine { request ->
            requests += request
            respond("""{"proof":"${answerWith(request)}"}""", HttpStatusCode.OK, jsonHeaders)
        }
        val api = LinqApiClient(ServerAddress("192.168.1.20", 48721), linqHttpClient(engine), tokenProvider = { token })
        assertEquals(VerifyResult.Verified, api.verifyServer("phone-1", token))
        val request = requests.single()
        assertEquals("/api/v1/verify", request.url.encodedPath)
        assertEquals("phone-1", request.headers[ApiPaths.HEADER_DEVICE_ID])
        assertNull(request.headers[HttpHeaders.Authorization], "no token before verification")
        assertFalse(request.url.toString().contains(token))
        val nonce = requireNotNull(ServerProof.decode(requireNotNull(request.url.parameters[ApiPaths.PARAM_NONCE])))
        assertEquals(32, nonce.size)

        answerWith = { proofFor(it, "some-other-token") }
        assertEquals(VerifyResult.WrongServer, api.verifyServer("phone-1", token))
        val replayed = proofFor(requests.first(), token)
        answerWith = { replayed }
        assertEquals(VerifyResult.WrongServer, api.verifyServer("phone-1", token), "a proof for another nonce fails")
        answerWith = { "garbage!!" }
        assertEquals(VerifyResult.WrongServer, api.verifyServer("phone-1", token))
        assertTrue(requests.map { it.url.parameters[ApiPaths.PARAM_NONCE] }.toSet().size == requests.size, "fresh nonce each time")
    }

    @Test
    fun verifyServerSeparatesWrongServersFromUnreachableOnes() = runTest {
        fun api(engine: MockEngine) = LinqApiClient(ServerAddress("192.168.1.20", 48721), linqHttpClient(engine))
        val notFound = MockEngine { respond("""{"error":"not_found"}""", HttpStatusCode.NotFound, jsonHeaders) }
        assertEquals(VerifyResult.WrongServer, api(notFound).verifyServer("phone-1", token))
        val router = MockEngine { respond("<html>router</html>", HttpStatusCode.OK) }
        assertEquals(VerifyResult.WrongServer, api(router).verifyServer("phone-1", token))
        val down = MockEngine { throw IOException("refused") }
        assertEquals(VerifyResult.Unreachable, api(down).verifyServer("phone-1", token))
        val busy = MockEngine { respond("""{"error":"rate_limited","retryAfterSeconds":5}""", HttpStatusCode.TooManyRequests, jsonHeaders) }
        assertEquals(VerifyResult.Unreachable, api(busy).verifyServer("phone-1", token))
        val broken = MockEngine { respondError(HttpStatusCode.InternalServerError) }
        assertEquals(VerifyResult.WrongServer, api(broken).verifyServer("phone-1", token))
    }

    /** A fake network: [servers] maps a port to the server id that answers there (null id = old server). */
    private class FakeNetwork(val servers: Map<Int, String?>, val probeDelayMillis: Long = 50, val verifyToken: String) {
        val lock = Mutex()
        var inFlight = 0
        var maxInFlight = 0
        val probedPorts = mutableListOf<Int>()
        val verifiedPorts = mutableListOf<Int>()

        val factory = LinqApiFactory { address, token ->
            val engine = MockEngine { request ->
                val port = request.url.port
                if (request.url.encodedPath == ApiPaths.VERIFY) {
                    verifiedPorts += port
                    val nonce = requireNotNull(ServerProof.decode(requireNotNull(request.url.parameters[ApiPaths.PARAM_NONCE])))
                    val proof = ServerProof.encode(ServerProof.proof(ServerProof.tokenHash(verifyToken), nonce))
                    return@MockEngine respond("""{"proof":"$proof"}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                delay(probeDelayMillis)
                if (port !in servers) throw IOException("refused")
                val id = servers[port]?.let { "\"$it\"" } ?: "null"
                respond("""{"app":"linq","version":"0.1.0","deviceName":"L","serverId":$id}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
            val real = LinqApiClient(address, linqHttpClient(engine), token?.let { value -> { value } })
            // Counted around the call itself, inside the scanner's permit (the engine may finish a cancelled call later).
            object : LinqApi by real {
                override suspend fun health() = lock.withLock {
                    inFlight++
                    maxInFlight = maxOf(maxInFlight, inFlight)
                    probedPorts += address.port
                }.let {
                    try {
                        real.health()
                    } finally {
                        withContext(NonCancellable) { lock.withLock { inFlight-- } }
                    }
                }
            }
        }
    }

    @Test
    fun theScanFindsTheServerOnTheNextPortAndVerifiesItBeforeSaving() = realTime {
        val net = FakeNetwork(mapOf(48722 to serverId), verifyToken = token)
        val info = PairingInfo("10.0.2.2", 48721, token, "LAPTOP", serverId)
        var saved: PairingInfo? = null
        val moved = PortScanner(net.factory).relocate(info, "phone-1") { saved = it }
        assertEquals(info.copy(port = 48722), moved)
        assertEquals(moved, saved)
        assertEquals(listOf(48722), net.verifiedPorts)
        assertFalse(48721 in net.probedPorts, "the port just tried is skipped")
    }

    @Test
    fun aServerWithAnotherIdIsIgnoredAndAnUnknownIdTakesTheFirstLinqServer() = realTime {
        val other = "11111111-2222-4333-8444-555555555555"
        val net = FakeNetwork(mapOf(48722 to other, 48725 to serverId), verifyToken = token)
        assertEquals(48725, PortScanner(net.factory).scan("10.0.2.2", 48721, serverId))
        assertEquals(48722, PortScanner(net.factory).scan("10.0.2.2", 48721, serverId = null))
    }

    @Test
    fun aFailedVerificationIsNotSaved() = realTime {
        val net = FakeNetwork(mapOf(48722 to serverId), verifyToken = "an-impostor-does-not-know-the-token")
        var saved = false
        assertNull(PortScanner(net.factory).relocate(PairingInfo("10.0.2.2", 48721, token, "L", serverId), "phone-1") { saved = true })
        assertFalse(saved)
    }

    @Test
    fun nothingFoundStaysWithinTheLimits() = realTime {
        val net = FakeNetwork(emptyMap(), probeDelayMillis = 1_000, verifyToken = token)
        val started = TimeSource.Monotonic.markNow()
        assertNull(PortScanner(net.factory).scan("10.0.2.2", 48721, serverId))
        assertTrue(net.maxInFlight <= PortScanner.MAX_PARALLEL, "at most 8 probes at once, was ${net.maxInFlight}")
        assertEquals((48722..48741).toList(), net.probedPorts.sorted(), "only the saved port's range, each once")
        // 20 probes, 8 at a time, each cut off at 400 ms: 3 rounds.
        val took = started.elapsedNow().inWholeMilliseconds
        assertTrue(took < 3 * PortScanner.PROBE_TIMEOUT_MILLIS + 900, "took $took ms")

        val shifted = FakeNetwork(emptyMap(), probeDelayMillis = 10, verifyToken = token)
        assertNull(PortScanner(shifted.factory).scan("10.0.2.2", 48730, serverId))
        assertEquals(((48731..48750) + (48721..48729)).sorted(), shifted.probedPorts.sorted(), "plus the default range")
    }
}
