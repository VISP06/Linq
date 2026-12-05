package com.vishruth.linq.net.server

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.data.PairedDeviceRepository
import com.vishruth.linq.net.ServerState
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

class ServerControllerTest {
    private val sockets = mutableListOf<ServerSocket>()
    private val controllers = mutableListOf<ServerController>()
    private val saved = mutableListOf<Int>()

    @AfterTest
    fun tearDown() {
        controllers.forEach { it.stop() }
        sockets.forEach { it.close() }
    }

    private fun freePort(): Int = ServerSocket(0).use { it.localPort }

    private fun block(port: Int) {
        sockets += ServerSocket(port, 0, InetAddress.getByName("0.0.0.0"))
    }

    private fun controller(savedPort: Int?, defaultPort: Int): ServerController {
        val clock = Clock { 0L }
        val devices = object : PairedDeviceRepository {
            override suspend fun pair(deviceId: String, deviceName: String, tokenHash: String, nowMillis: Long) = Unit
            override suspend fun getAll() = emptyList<com.vishruth.linq.model.PairedDevice>()
            override fun observeAll() = flowOf(emptyList<com.vishruth.linq.model.PairedDevice>())
            override suspend fun remove(deviceId: String) = false
            override suspend fun touch(deviceId: String, nowMillis: Long) = Unit
            override suspend fun rename(deviceId: String, deviceName: String) = false
        }
        val dependencies = ServerDependencies(
            deviceName = { "Test" },
            pairing = PairingManager(clock, devices, ConsoleLogger),
            devices = devices,
            items = FakeItemRepository(),
            files = FakeFileStore(),
            connectedPhones = ConnectedPhones(),
            clock = clock,
        )
        return ServerController(
            savedPort = MutableStateFlow(savedPort),
            savePort = { saved += it },
            dependencies = dependencies,
            logger = ConsoleLogger,
            defaultPort = defaultPort,
            host = "127.0.0.1",
        ).also { controllers += it }
    }

    private fun healthStatus(port: Int): Int {
        val connection = URI("http://127.0.0.1:$port/api/v1/health").toURL().openConnection() as HttpURLConnection
        return try {
            connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    @Test
    fun startsOnTheDefaultPortAndSavesIt() = runBlocking {
        val port = freePort()
        val controller = controller(savedPort = null, defaultPort = port)
        assertEquals(ServerState.Stopped, controller.state.value)
        controller.start()
        assertEquals(ServerState.Running(port), controller.state.value)
        assertEquals(listOf(port), saved)
        assertEquals(200, healthStatus(port))
    }

    @Test
    fun fallsBackToTheNextFreePortWhenTheDefaultIsTaken() = runBlocking {
        val port = freePort()
        block(port)
        val controller = controller(savedPort = null, defaultPort = port)
        controller.start()
        val running = assertIs<ServerState.Running>(controller.state.value)
        assertTrue(running.port in port + 1..port + ServerController.MAX_PORT_OFFSET, "port ${running.port}")
        assertEquals(listOf(running.port), saved)
        assertEquals(200, healthStatus(running.port))
    }

    @Test
    fun triesTheSavedPortFirst() = runBlocking {
        val first = freePort()
        val second = freePort()
        val controller = controller(savedPort = second, defaultPort = first)
        controller.start()
        assertEquals(ServerState.Running(second), controller.state.value)
    }

    @Test
    fun stopFreesThePortAndReportsStopped() = runBlocking {
        val port = freePort()
        val controller = controller(savedPort = null, defaultPort = port)
        controller.start()
        controller.stop()
        assertEquals(ServerState.Stopped, controller.state.value)
        ServerSocket(port).close()
    }

    @Test
    fun reportsFailureWhenNoPortIsFree() = runBlocking {
        val base = freePort()
        val blocked = (base..base + ServerController.MAX_PORT_OFFSET).filter { runCatching { block(it) }.isSuccess }
        if (blocked.size < ServerController.MAX_PORT_OFFSET + 1) return@runBlocking
        val controller = controller(savedPort = null, defaultPort = base)
        controller.start()
        assertIs<ServerState.Failed>(controller.state.value)
        assertTrue(saved.isEmpty())
    }
}
