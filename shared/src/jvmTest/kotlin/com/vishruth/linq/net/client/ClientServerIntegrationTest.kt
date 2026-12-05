package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.server.ServerTestFixture
import com.vishruth.linq.net.server.linqModule
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The real server module from M3 and the real client, connected through `testApplication`. */
class ClientServerIntegrationTest {

    @Test
    fun pairUseLockOutAndRevoke() {
        val fixture = ServerTestFixture()
        try {
            testApplication {
                application { linqModule(fixture.dependencies) }
                val address = ServerAddress("localhost", 80)
                var token: String? = null
                val api = LinqApiClient(address, client) { token }

                val health = assertIs<AppResult.Success<HealthResponse>>(api.health())
                assertEquals(ServerTestFixture.SERVER_NAME, health.value.deviceName)

                val pin = fixture.pairing.startPairing().pin
                val paired = assertIs<AppResult.Success<PairResponse>>(api.pair(pin, "phone-1", "Pixel"))
                token = paired.value.token
                assertEquals(ServerTestFixture.SERVER_NAME, paired.value.serverDeviceName)

                val me = assertIs<AppResult.Success<MeResponse>>(api.me())
                assertEquals("phone-1", me.value.deviceId)

                val newPin = fixture.pairing.startPairing().pin
                val wrong = if (newPin == "000000") "000001" else "000000"
                assertEquals(ApiError.WrongPin, assertIs<AppResult.Failure>(api.pair(wrong, "phone-2", "Other")).error)
                repeat(4) { api.pair(wrong, "phone-2", "Other") }
                val locked = assertIs<AppResult.Failure>(api.pair(newPin, "phone-2", "Other")).error
                assertIs<ApiError.LockedOut>(locked)
                assertTrue(locked.retryAfterSeconds in 1..60)

                assertIs<AppResult.Success<Unit>>(api.unpair())
                assertEquals(ApiError.Unauthorized, assertIs<AppResult.Failure>(api.me()).error)
                assertTrue(fixture.realDevices.getAll().isEmpty())
            }
        } finally {
            fixture.close()
        }
    }
}
