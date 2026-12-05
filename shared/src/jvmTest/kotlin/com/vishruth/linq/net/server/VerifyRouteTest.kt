package com.vishruth.linq.net.server

import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.ServerProof
import com.vishruth.linq.net.VerifyResponse
import com.vishruth.linq.net.client.LinqApiClient
import com.vishruth.linq.net.client.ServerAddress
import com.vishruth.linq.net.client.VerifyResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VerifyRouteTest {
    private val nonce = ByteArray(24) { (it * 7).toByte() }

    private suspend fun HttpClient.pairToken(fixture: ServerTestFixture, deviceId: String = "phone-1"): String =
        pairWith(fixture.pairing.startPairing().pin, deviceId = deviceId).body<PairResponse>().token

    private suspend fun HttpClient.verify(deviceId: String?, nonce: String?): HttpResponse = get(ApiPaths.VERIFY) {
        nonce?.let { parameter(ApiPaths.PARAM_NONCE, it) }
        deviceId?.let { header(ApiPaths.HEADER_DEVICE_ID, it) }
    }

    @Test
    fun aPairedDeviceGetsTheProofForItsToken() = runServerTest { client, fixture ->
        val token = client.pairToken(fixture)
        val response = client.verify("phone-1", ServerProof.encode(nonce))
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        val proof = requireNotNull(ServerProof.decode(response.body<VerifyResponse>().proof))
        assertContentEquals(ServerProof.proof(ServerProof.tokenHash(token), nonce), proof)
        assertFalse(proof.contentEquals(ServerProof.proof(ServerProof.tokenHash("wrong-token"), nonce)), "a wrong token fails")
        val other = ServerProof.decode(client.verify("phone-1", ServerProof.encode(ByteArray(24) { 1 })).body<VerifyResponse>().proof)
        assertFalse(proof.contentEquals(other), "a proof is bound to its nonce, so a replay for another nonce fails")
    }

    @Test
    fun unknownAndUnpairedDevicesGetNotFound() = runServerTest { client, fixture ->
        val unknown = client.verify("nobody", ServerProof.encode(nonce))
        assertEquals(HttpStatusCode.NotFound, unknown.status)
        assertEquals(ErrorResponse(ErrorCodes.NOT_FOUND), unknown.body<ErrorResponse>())

        val token = client.pairToken(fixture, "phone-2")
        assertEquals(HttpStatusCode.OK, client.verify("phone-2", ServerProof.encode(nonce)).status)
        client.delete(ApiPaths.PAIR) { bearerAuth(token) }
        val revoked = client.verify("phone-2", ServerProof.encode(nonce))
        assertEquals(HttpStatusCode.NotFound, revoked.status)
        assertEquals(ErrorResponse(ErrorCodes.NOT_FOUND), revoked.body<ErrorResponse>(), "same shape as unknown")
    }

    @Test
    fun malformedRequestsAreRejected() = runServerTest { client, _ ->
        val cases = listOf(
            client.verify("phone-1", null),
            client.verify(null, ServerProof.encode(nonce)),
            client.verify("phone-1", "!!!"),
            client.verify("phone-1", ServerProof.encode(ByteArray(15))),
            client.verify("phone-1", ServerProof.encode(ByteArray(33))),
            client.verify("bad id with spaces", ServerProof.encode(nonce)),
        )
        cases.forEachIndexed { index, response -> assertEquals(HttpStatusCode.BadRequest, response.status, "case $index") }
    }

    @Test
    fun thirtyRequestsPerMinutePerAddress() = runServerTest { client, fixture ->
        repeat(30) { assertEquals(HttpStatusCode.NotFound, client.verify("nobody", ServerProof.encode(nonce)).status, "request $it") }
        val limited = client.verify("nobody", ServerProof.encode(nonce))
        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertEquals(ErrorCodes.RATE_LIMITED, limited.body<ErrorResponse>().error)
        fixture.advanceSeconds(61)
        assertEquals(HttpStatusCode.NotFound, client.verify("nobody", ServerProof.encode(nonce)).status)
    }

    @Test
    fun thePhoneClientVerifiesWithoutEverSendingTheToken() = runServerTest { client, fixture ->
        val token = client.pairToken(fixture)
        val seen = CopyOnWriteArrayList<String>()
        val spy = createClient {
            install(
                createClientPlugin("spy") {
                    onRequest { request, _ ->
                        seen += request.url.buildString()
                        seen += request.headers.entries().flatMap { (name, values) -> values.map { "$name: $it" } }
                    }
                },
            )
        }
        val api = LinqApiClient(ServerAddress("localhost", 80), spy, tokenProvider = { token })
        assertEquals(VerifyResult.Verified, api.verifyServer("phone-1", token))
        assertEquals(VerifyResult.WrongServer, api.verifyServer("phone-1", "not-the-token"))
        assertEquals(VerifyResult.WrongServer, api.verifyServer("nobody", token))
        assertTrue(seen.isNotEmpty())
        assertTrue(seen.none { token in it }, "the token is never sent")
        assertTrue(seen.none { it.startsWith(HttpHeaders.Authorization) })
    }

    @Test
    fun healthCarriesTheServerId() = runServerTest(ServerTestFixture(serverId = "6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c")) { client, _ ->
        assertEquals("6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c", client.get(ApiPaths.HEALTH).body<HealthResponse>().serverId)
    }

    @Test
    fun anOldServerWithoutAnIdStillParses() = runServerTest { client, _ ->
        assertNull(client.get(ApiPaths.HEALTH).body<HealthResponse>().serverId)
    }
}
