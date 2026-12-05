package com.vishruth.linq.app

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SingleInstanceGuardTest {
    private val port = ServerSocket(0).use { it.localPort }
    private val guards = mutableListOf<SingleInstanceGuard>()

    @AfterTest
    fun tearDown() {
        guards.forEach { it.release() }
    }

    private fun guard(onShow: () -> Unit = {}) = SingleInstanceGuard(port, onShow, timeoutMillis = 500).also { guards += it }

    @Test
    fun theFirstInstanceIsPrimaryAndASecondOneDeliversShow() {
        val shown = CountDownLatch(1)
        assertEquals(InstanceRole.PRIMARY, guard { shown.countDown() }.acquire())
        assertEquals(InstanceRole.SECONDARY, guard().acquire())
        assertTrue(shown.await(2, TimeUnit.SECONDS))
    }

    @Test
    fun anythingButShowIsIgnored() {
        val shows = AtomicInteger()
        assertEquals(InstanceRole.PRIMARY, guard { shows.incrementAndGet() }.acquire())
        for (message in listOf("SHOWX", "show", "HELLO", "S".repeat(100), "")) {
            Socket(InetAddress.getByName("127.0.0.1"), port).use { socket ->
                socket.getOutputStream().write(message.encodeToByteArray())
                socket.shutdownOutput()
                assertEquals(-1, socket.getInputStream().read())
            }
        }
        val shown = CountDownLatch(1)
        guards.first().release()
        guards.clear()
        assertEquals(InstanceRole.PRIMARY, guard { shown.countDown() }.acquire())
        assertEquals(InstanceRole.SECONDARY, guard().acquire())
        assertTrue(shown.await(2, TimeUnit.SECONDS))
        assertEquals(0, shows.get())
    }

    @Test
    fun aSilentClientTimesOutWithoutBlockingOthers() {
        val shown = CountDownLatch(1)
        assertEquals(InstanceRole.PRIMARY, guard { shown.countDown() }.acquire())
        Socket(InetAddress.getByName("127.0.0.1"), port).use {
            assertEquals(InstanceRole.SECONDARY, guard().acquire())
        }
        assertTrue(shown.await(3, TimeUnit.SECONDS))
    }

    @Test
    fun releaseFreesThePort() {
        val first = guard()
        assertEquals(InstanceRole.PRIMARY, first.acquire())
        first.release()
        ServerSocket(port, 50, InetAddress.getByName("127.0.0.1")).close()
        assertEquals(InstanceRole.PRIMARY, guard().acquire())
    }

    @Test
    fun aForeignProgramOnThePortIsDetected() {
        ServerSocket(port, 50, InetAddress.getByName("127.0.0.1")).use { foreign ->
            val acceptor = Thread {
                runCatching { foreign.accept().use { it.getInputStream().readNBytes(4) } }
            }.apply { isDaemon = true; start() }
            assertEquals(InstanceRole.GUARD_UNAVAILABLE, guard().acquire())
            acceptor.join(2_000)
        }
    }
}
