package com.vishruth.linq.net.server

import com.vishruth.linq.model.PairedDevice
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ServerApiTest {

    private suspend fun HttpResponse.error(): ErrorResponse = body()

    private suspend fun io.ktor.client.HttpClient.pairedToken(fixture: ServerTestFixture, deviceId: String = "phone-1"): String {
        val pin = fixture.pairing.startPairing().pin
        val response = pairWith(pin, deviceId)
        assertEquals(HttpStatusCode.OK, response.status)
        return response.body<PairResponse>().token
    }

    @Test
    fun healthNeedsNoAuthAndDescribesTheServer() = runServerTest { client, _ ->
        val response = client.get(ApiPaths.HEALTH)
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.body<HealthResponse>()
        assertEquals("linq", body.app)
        assertEquals(ServerTestFixture.SERVER_NAME, body.deviceName)
        assertTrue(body.version.isNotBlank())
        assertTrue(response.bodyAsText().contains("\"app\":\"linq\""))
    }

    @Test
    fun pairingGivesATokenThatWorksOnMe() = runServerTest { client, fixture ->
        val pin = fixture.pairing.startPairing().pin
        val response = client.pairWith(pin, deviceId = "phone-1", deviceName = "  Pixel 8  ")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        val paired = response.body<PairResponse>()
        assertEquals(ServerTestFixture.SERVER_NAME, paired.serverDeviceName)
        assertEquals(43, paired.token.length)

        val me = client.get(ApiPaths.ME) { bearerAuth(paired.token) }
        assertEquals(HttpStatusCode.OK, me.status)
        assertEquals(MeResponse(ServerTestFixture.SERVER_NAME, "phone-1"), me.body<MeResponse>())

        val stored = fixture.realDevices.getAll().single()
        assertEquals("Pixel 8", stored.deviceName)
        assertEquals(TokenHasher.sha256Hex(paired.token), stored.tokenHash)
        assertNotEquals(paired.token, stored.tokenHash)
    }

    @Test
    fun wrongPinIsRefused() = runServerTest { client, fixture ->
        val pin = fixture.pairing.startPairing().pin
        val wrong = if (pin == "000000") "000001" else "000000"
        val response = client.pairWith(wrong)
        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(ErrorResponse(ErrorCodes.WRONG_PIN), response.error())
        assertEquals(emptyList<PairedDevice>(), fixture.realDevices.getAll())
    }

    @Test
    fun noActivePinAndExpiredPinBothReportPinExpired() = runServerTest { client, fixture ->
        assertEquals(ErrorResponse(ErrorCodes.PIN_EXPIRED), client.pairWith("123456").error())

        val pin = fixture.pairing.startPairing().pin
        fixture.advanceSeconds(120)
        val expired = client.pairWith(pin)
        assertEquals(HttpStatusCode.Gone, expired.status)
        assertEquals(ErrorResponse(ErrorCodes.PIN_EXPIRED), expired.error())
    }

    @Test
    fun aPinWorksOnlyOnce() = runServerTest { client, fixture ->
        val pin = fixture.pairing.startPairing().pin
        assertEquals(HttpStatusCode.OK, client.pairWith(pin, "phone-1").status)
        val second = client.pairWith(pin, "phone-2")
        assertEquals(HttpStatusCode.Gone, second.status)
        assertEquals(1, fixture.realDevices.getAll().size)
    }

    @Test
    fun aNewPairingInvalidatesTheOldPin() = runServerTest { client, fixture ->
        val old = fixture.pairing.startPairing().pin
        val new = generateSequence { fixture.pairing.startPairing().pin }.first { it != old }
        assertEquals(HttpStatusCode.Forbidden, client.pairWith(old).status)
        assertEquals(HttpStatusCode.OK, client.pairWith(new).status)
    }

    @Test
    fun fiveWrongPinsLockPairingForSixtySecondsThenItIsReleased() = runServerTest { client, fixture ->
        val pin = fixture.pairing.startPairing().pin
        val wrong = if (pin == "000000") "000001" else "000000"
        repeat(5) { assertEquals(ErrorResponse(ErrorCodes.WRONG_PIN), client.pairWith(wrong).error()) }

        val locked = client.pairWith(pin)
        assertEquals(HttpStatusCode.TooManyRequests, locked.status)
        assertEquals("60", locked.headers[HttpHeaders.RetryAfter])
        assertEquals(ErrorResponse(ErrorCodes.LOCKED_OUT, retryAfterSeconds = 60), locked.error())

        fixture.advanceSeconds(59)
        val stillLocked = client.pairWith(pin).error()
        assertEquals(ErrorCodes.LOCKED_OUT, stillLocked.error)
        assertEquals(1, stillLocked.retryAfterSeconds)

        fixture.advanceSeconds(1)
        val fresh = fixture.pairing.startPairing().pin
        assertEquals(HttpStatusCode.OK, client.pairWith(fresh).status)
    }

    @Test
    fun pairingAgainWithTheSameDeviceReplacesTheOldToken() = runServerTest { client, fixture ->
        val oldToken = client.pairedToken(fixture)
        val newToken = client.pairedToken(fixture)
        assertNotEquals(oldToken, newToken)
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiPaths.ME) { bearerAuth(oldToken) }.status)
        assertEquals(HttpStatusCode.OK, client.get(ApiPaths.ME) { bearerAuth(newToken) }.status)
        assertEquals(1, fixture.realDevices.getAll().size)
    }

    @Test
    fun deletePairRevokesTheCallingDevice() = runServerTest { client, fixture ->
        val token = client.pairedToken(fixture)
        val other = client.pairedToken(fixture, deviceId = "phone-2")

        assertEquals(HttpStatusCode.NoContent, client.delete(ApiPaths.PAIR) { bearerAuth(token) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiPaths.ME) { bearerAuth(token) }.status)
        assertEquals(HttpStatusCode.OK, client.get(ApiPaths.ME) { bearerAuth(other) }.status)
        assertEquals(listOf("phone-2"), fixture.realDevices.getAll().map { it.deviceId })
        assertEquals(HttpStatusCode.Unauthorized, client.delete(ApiPaths.PAIR).status)
    }

    @Test
    fun protectedRoutesNeedAValidToken() = runServerTest { client, fixture ->
        client.pairedToken(fixture)

        val missing = client.get(ApiPaths.ME)
        assertEquals(HttpStatusCode.Unauthorized, missing.status)
        assertEquals(ErrorResponse(ErrorCodes.UNAUTHORIZED), missing.error())

        val bad = client.get(ApiPaths.ME) { bearerAuth("not-a-real-token") }
        assertEquals(HttpStatusCode.Unauthorized, bad.status)
        assertEquals(ErrorResponse(ErrorCodes.UNAUTHORIZED), bad.error())

        val wrongScheme = client.get(ApiPaths.ME) { header(HttpHeaders.Authorization, "Basic abc") }
        assertEquals(HttpStatusCode.Unauthorized, wrongScheme.status)

        val huge = client.get(ApiPaths.ME) { bearerAuth("x".repeat(5000)) }
        assertEquals(HttpStatusCode.Unauthorized, huge.status)
    }

    @Test
    fun sourcesOutsideThePrivateNetworkGet403OnEveryRoute() = runServerTest { client, fixture ->
        val token = client.pairedToken(fixture)
        fixture.addressAllowed = false
        for (response in listOf(
            client.get(ApiPaths.HEALTH),
            client.get(ApiPaths.ME) { bearerAuth(token) },
            client.pairWith("123456"),
            client.get("/api/v1/unknown"),
        )) {
            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals(ErrorResponse(ErrorCodes.FORBIDDEN_NETWORK), response.error())
        }
        assertTrue(fixture.seenAddresses.isNotEmpty())
        fixture.addressAllowed = true
        assertEquals(HttpStatusCode.OK, client.get(ApiPaths.HEALTH).status)
    }

    @Test
    fun oversizedJsonBodyIsRejectedWith413() = runServerTest { client, fixture ->
        val pin = fixture.pairing.startPairing().pin
        val response = client.post(ApiPaths.PAIR) {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("{\"pin\":\"$pin\",\"deviceId\":\"d\",\"deviceName\":\"${"a".repeat(1_100_000)}\"}")
        }
        assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
        assertEquals(ErrorResponse(ErrorCodes.PAYLOAD_TOO_LARGE), response.error())
        assertEquals(emptyList<PairedDevice>(), fixture.realDevices.getAll())
    }

    @Test
    fun malformedRequestsGet400() = runServerTest { client, fixture ->
        val pin = fixture.pairing.startPairing().pin
        suspend fun send(body: String) = client.post(ApiPaths.PAIR) {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(body)
        }
        for (body in listOf(
            "not json",
            "{}",
            "{\"pin\":\"12\",\"deviceId\":\"d\",\"deviceName\":\"n\"}",
            "{\"pin\":\"$pin\",\"deviceId\":\"bad id!\",\"deviceName\":\"n\"}",
            "{\"pin\":\"$pin\",\"deviceId\":\"d\",\"deviceName\":\"   \"}",
            "{\"pin\":\"$pin\",\"deviceId\":\"d\",\"deviceName\":\"${"n".repeat(65)}\"}",
        )) {
            val response = send(body)
            assertEquals(HttpStatusCode.BadRequest, response.status, body)
            assertEquals(ErrorResponse(ErrorCodes.BAD_REQUEST), response.error())
        }
        assertEquals(HttpStatusCode.OK, client.pairWith(pin).status)
    }

    @Test
    fun pairRequestsAreRateLimitedPerAddress() = runServerTest { client, fixture ->
        suspend fun malformed() = client.post(ApiPaths.PAIR) {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("{}")
        }
        repeat(20) { assertEquals(HttpStatusCode.BadRequest, malformed().status) }
        val limited = malformed()
        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertEquals(ErrorCodes.RATE_LIMITED, limited.error().error)
        assertNotNull(limited.headers[HttpHeaders.RetryAfter])

        fixture.advanceSeconds(61)
        assertEquals(HttpStatusCode.BadRequest, malformed().status)
    }

    @Test
    fun unknownRoutesAndMethodsGetJsonErrors() = runServerTest { client, _ ->
        val notFound = client.get("/api/v1/nope")
        assertEquals(HttpStatusCode.NotFound, notFound.status)
        assertEquals(ErrorResponse(ErrorCodes.NOT_FOUND), notFound.error())
    }

    @Test
    fun lastSeenIsUpdatedAtMostOncePerMinute() = runServerTest { client, fixture ->
        val token = client.pairedToken(fixture)
        val pairedAt = fixture.nowMillis
        suspend fun lastSeen() = fixture.realDevices.getAll().single().lastSeenAt

        fixture.advanceSeconds(10)
        client.get(ApiPaths.ME) { bearerAuth(token) }
        assertEquals(fixture.nowMillis, lastSeen())
        val firstTouch = fixture.nowMillis

        fixture.advanceSeconds(30)
        client.get(ApiPaths.ME) { bearerAuth(token) }
        assertEquals(firstTouch, lastSeen())

        fixture.advanceSeconds(31)
        client.get(ApiPaths.ME) { bearerAuth(token) }
        assertEquals(fixture.nowMillis, lastSeen())
        assertTrue(pairedAt < lastSeen())
    }

    @Test
    fun serverErrorsNeverLeakDetails() {
        val fixture = ServerTestFixture { real ->
            object : com.vishruth.linq.data.PairedDeviceRepository by real {
                override suspend fun getAll(): List<PairedDevice> =
                    throw IllegalStateException("secret internal detail at com.vishruth.linq.Secret.kt:42")
            }
        }
        runServerTest(fixture) { client, _ ->
            val response = client.get(ApiPaths.ME) { bearerAuth("anything") }
            assertEquals(HttpStatusCode.InternalServerError, response.status)
            val text = response.bodyAsText()
            assertEquals(ErrorResponse(ErrorCodes.INTERNAL_ERROR), response.error())
            for (leak in listOf("secret", "Exception", "com.vishruth", ".kt", "at ")) {
                assertFalse(text.contains(leak), "body leaked '$leak': $text")
            }
        }
    }

    @Test
    fun errorBodiesContainNoStackTraces() = runServerTest { client, fixture ->
        val pin = fixture.pairing.startPairing().pin
        val bodies = listOf(
            client.pairWith(if (pin == "000000") "000001" else "000000"),
            client.get(ApiPaths.ME),
            client.get("/nope"),
            client.pairWith("bad"),
        ).map { it.bodyAsText() }
        for (text in bodies) {
            assertFalse(text.contains("Exception") || text.contains("\tat ") || text.contains(".kt"), text)
        }
    }
}
