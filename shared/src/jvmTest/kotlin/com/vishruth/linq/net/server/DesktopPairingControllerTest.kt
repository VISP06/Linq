package com.vishruth.linq.net.server

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.TestDispatchers
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.PairResponse
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

class DesktopPairingControllerTest {

    @Test
    fun aPhoneThatUnpairsItselfDisappearsFromThePairedList() = runServerTest { client, fixture ->
        val scope = CoroutineScope(SupervisorJob())
        try {
            val server = ServerController(MutableStateFlow(null), {}, fixture.dependencies, ConsoleLogger)
            val controller = DesktopPairingController(server, fixture.pairing, fixture.devices, fixture.connectedPhones, scope, TestDispatchers) {
                listOf("192.168.1.20")
            }
            val token = client.pairWith(fixture.pairing.startPairing().pin, deviceId = "phone-1").body<PairResponse>().token
            assertEquals(listOf("phone-1"), controller.pairedDevices.first().map { it.deviceId })

            client.delete(ApiPaths.PAIR) { bearerAuth(token) }
            assertEquals(emptyList(), controller.pairedDevices.first())
        } finally {
            scope.cancel()
        }
    }
}
