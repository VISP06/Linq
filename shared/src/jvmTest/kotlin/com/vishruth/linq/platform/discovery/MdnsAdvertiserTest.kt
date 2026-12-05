package com.vishruth.linq.platform.discovery

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.platform.AdvertiserState
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class MdnsAdvertiserTest {
    private val id = "6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c"
    private val enabled = MutableStateFlow(true)
    private val server = MutableStateFlow<ServerState>(ServerState.Running(48721))
    private val addresses = MutableStateFlow(listOf("192.168.1.20"))
    private val name = MutableStateFlow("LAPTOP-1")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** "register address:port name" and "close address:port" in order. */
    private val log = CopyOnWriteArrayList<String>()
    private val txts = CopyOnWriteArrayList<Map<String, String>>()
    private var failOn: Set<String> = emptySet()
    private var closeBlocker: CountDownLatch? = null

    private val registrar = MdnsRegistrar { address, instance, port, txt ->
        if (address in failOn) throw java.io.IOException("bind failed")
        log += "register $address:$port $instance"
        txts += txt
        MdnsRegistration {
            closeBlocker?.await()
            log += "close $address:$port"
        }
    }

    private val advertiser = MdnsAdvertiser(
        enabled, server, addresses, name, MutableStateFlow(id), registrar, scope, Dispatchers.IO, ConsoleLogger, closeTimeoutMillis = 300,
    )

    @AfterTest
    fun cleanUp() {
        closeBlocker?.countDown()
        scope.cancel()
    }

    private suspend fun eventually(condition: () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(10) }

    @Test
    fun announcesEachAddressWithTheTxtContractAndFollowsChanges() = runBlocking<Unit> {
        advertiser.start()
        eventually { advertiser.state.value == AdvertiserState.Advertising(listOf("192.168.1.20")) }
        assertEquals(listOf("register 192.168.1.20:48721 LAPTOP-1"), log.toList())
        assertEquals(mapOf("v" to "1", "id" to id, "name" to "LAPTOP-1"), txts.single(), "no token, no PIN")

        addresses.value = listOf("192.168.1.20", "10.0.0.5")
        eventually { log.size == 2 }
        assertEquals("register 10.0.0.5:48721 LAPTOP-1", log.last())

        addresses.value = listOf("10.0.0.5")
        eventually { log.size == 3 }
        assertEquals("close 192.168.1.20:48721", log.last())

        server.value = ServerState.Running(48722)
        eventually { log.size == 5 }
        assertEquals(listOf("close 10.0.0.5:48721", "register 10.0.0.5:48722 LAPTOP-1"), log.takeLast(2))

        name.value = "NEW-NAME"
        eventually { log.size == 7 }
        assertEquals("register 10.0.0.5:48722 NEW-NAME", log.last())
        advertiser.stop()
    }

    @Test
    fun turningTheSwitchOffUnregistersAtOnceAndOnTurnsItBack() = runBlocking<Unit> {
        advertiser.start()
        eventually { log.size == 1 }
        enabled.value = false
        eventually { advertiser.state.value == AdvertiserState.Off }
        assertEquals("close 192.168.1.20:48721", log.last())
        enabled.value = true
        eventually { log.size == 3 }
        server.value = ServerState.Stopped
        eventually { advertiser.state.value == AdvertiserState.Off && log.size == 4 }
        advertiser.stop()
    }

    @Test
    fun refreshReannouncesEverything() = runBlocking<Unit> {
        advertiser.start()
        eventually { log.size == 1 }
        advertiser.refresh()
        eventually { log.size == 3 }
        assertEquals(listOf("close 192.168.1.20:48721", "register 192.168.1.20:48721 LAPTOP-1"), log.takeLast(2))
        advertiser.stop()
    }

    @Test
    fun failuresAreReportedAndOthersStillAnnounce() = runBlocking<Unit> {
        failOn = setOf("10.0.0.5")
        addresses.value = listOf("192.168.1.20", "10.0.0.5")
        advertiser.start()
        eventually { advertiser.state.value == AdvertiserState.Advertising(listOf("192.168.1.20")) }
        addresses.value = listOf("10.0.0.5")
        eventually { advertiser.state.value is AdvertiserState.Failed }
        addresses.value = emptyList()
        eventually { (advertiser.state.value as? AdvertiserState.Failed)?.message == MdnsAdvertiser.NO_ADDRESS }
        advertiser.stop()
    }

    @Test
    fun stopIsBoundedEvenWhenClosingHangs() = runBlocking<Unit> {
        advertiser.start()
        eventually { log.size == 1 }
        closeBlocker = CountDownLatch(1)
        val started = System.nanoTime()
        advertiser.stop()
        val tookMillis = (System.nanoTime() - started) / 1_000_000
        assertTrue(tookMillis < 2_000, "stop took $tookMillis ms")
        assertIs<AdvertiserState.Off>(advertiser.state.value)
    }
}
