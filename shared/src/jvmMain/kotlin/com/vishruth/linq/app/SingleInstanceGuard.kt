package com.vishruth.linq.app

import java.io.IOException
import java.net.BindException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

enum class InstanceRole {
    /** This process owns the guard port. It runs the app and listens for "SHOW" requests. */
    PRIMARY,

    /** Another Linq is running and was asked to show its window. This process should exit. */
    SECONDARY,

    /** The port is taken by something that is not Linq. Run as primary without the guard. */
    GUARD_UNAVAILABLE,
}

/**
 * Keeps one desktop Linq per user session. The first instance binds 127.0.0.1:[port]; a later instance connects,
 * sends the 4-byte message `SHOW` and waits for the 4-byte answer `LINQ` (which proves the port belongs to Linq).
 * The listener reads at most [MAX_MESSAGE_BYTES] with a short timeout and ignores anything that is not `SHOW`.
 */
class SingleInstanceGuard(
    private val port: Int = DEFAULT_PORT,
    private val onShowRequested: () -> Unit,
    private val timeoutMillis: Int = TIMEOUT_MILLIS,
) {
    private var server: ServerSocket? = null

    fun acquire(): InstanceRole {
        val bound = try {
            ServerSocket().apply {
                reuseAddress = false
                bind(InetSocketAddress(LOOPBACK, port))
            }
        } catch (_: BindException) {
            return if (notifyPrimary()) InstanceRole.SECONDARY else InstanceRole.GUARD_UNAVAILABLE
        } catch (_: IOException) {
            return InstanceRole.GUARD_UNAVAILABLE
        }
        server = bound
        thread(name = "linq-single-instance", isDaemon = true) { listen(bound) }
        return InstanceRole.PRIMARY
    }

    /** Stops listening and frees the port. */
    fun release() {
        server?.close()
        server = null
    }

    private fun listen(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: IOException) {
                return
            }
            client.use { handle(it) }
        }
    }

    private fun handle(client: Socket) {
        try {
            client.soTimeout = timeoutMillis
            if (readMessage(client).contentEquals(SHOW)) {
                client.getOutputStream().apply {
                    write(ACK)
                    flush()
                }
                onShowRequested()
            }
        } catch (_: IOException) {
            // A broken or slow client is ignored.
        }
    }

    /** Reads until end of stream, the byte cap, or the timeout. */
    private fun readMessage(client: Socket): ByteArray {
        val buffer = ByteArray(MAX_MESSAGE_BYTES)
        var length = 0
        val input = client.getInputStream()
        try {
            while (length < MAX_MESSAGE_BYTES) {
                val read = input.read(buffer, length, MAX_MESSAGE_BYTES - length)
                if (read < 0) break
                length += read
            }
        } catch (_: SocketTimeoutException) {
            return ByteArray(0)
        }
        return buffer.copyOf(length)
    }

    /** Asks the primary to show itself. Returns true only if a Linq answered. */
    private fun notifyPrimary(): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(LOOPBACK, port), timeoutMillis)
            // Wait longer than the primary's read timeout, in case it is still busy with another client.
            socket.soTimeout = timeoutMillis * ANSWER_WAIT_FACTOR
            socket.getOutputStream().apply {
                write(SHOW)
                flush()
            }
            socket.shutdownOutput()
            socket.getInputStream().readNBytes(ACK.size).contentEquals(ACK)
        }
    } catch (_: IOException) {
        false
    }

    companion object {
        const val DEFAULT_PORT = 48730
        const val MAX_MESSAGE_BYTES = 16
        private const val TIMEOUT_MILLIS = 1_000
        private const val ANSWER_WAIT_FACTOR = 3
        private val LOOPBACK: InetAddress = InetAddress.getByName("127.0.0.1")
        private val SHOW = "SHOW".encodeToByteArray()
        private val ACK = "LINQ".encodeToByteArray()
    }
}
