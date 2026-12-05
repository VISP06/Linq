package com.vishruth.linq.net.server

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.net.ServerState
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import java.io.IOException
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs the Ktor CIO server. It tries the port saved in settings first, then [defaultPort] up to
 * `defaultPort + MAX_PORT_OFFSET`, and saves the port it ended up on.
 */
class ServerController(
    private val savedPort: Flow<Int?>,
    private val savePort: suspend (Int) -> Unit,
    private val dependencies: ServerDependencies,
    private val logger: Logger,
    private val defaultPort: Int = Constants.DEFAULT_PORT,
    private val host: String = "0.0.0.0",
) : AppService {
    constructor(settings: SettingsStore, dependencies: ServerDependencies, logger: Logger) :
        this(settings.serverPort, settings::setServerPort, dependencies, logger)

    private val mutex = Mutex()
    private val mutableState = MutableStateFlow<ServerState>(ServerState.Stopped)
    private var server: EmbeddedServer<*, *>? = null

    val state: StateFlow<ServerState> = mutableState.asStateFlow()

    override suspend fun start() {
        mutex.withLock { startLocked() }
    }

    private suspend fun startLocked() {
        if (server != null) return
        mutableState.value = ServerState.Starting
        val candidates = (listOfNotNull(savedPort.first()) + (defaultPort..defaultPort + MAX_PORT_OFFSET)).distinct()
        for (port in candidates) {
            val started = tryStart(port) ?: continue
            server = started
            savePort(port)
            mutableState.value = ServerState.Running(port)
            logger.info(TAG, "Server listening on port $port")
            return
        }
        val message = "No free port between $defaultPort and ${defaultPort + MAX_PORT_OFFSET}"
        logger.warn(TAG, message)
        mutableState.value = ServerState.Failed(message)
    }

    /** Stops and starts the server again (for example when it stopped answering after a sleep). */
    suspend fun restart() {
        mutex.withLock {
            stop()
            startLocked()
        }
    }

    override fun stop() {
        val running = server ?: return
        server = null
        running.stop(STOP_GRACE_MILLIS, STOP_TIMEOUT_MILLIS)
        mutableState.value = ServerState.Stopped
        logger.info(TAG, "Server stopped")
    }

    /**
     * Starts a server on [port], or returns null if the port cannot be bound. The engine is started on its own
     * thread so that its coroutines do not become children of the caller.
     */
    private suspend fun tryStart(port: Int): EmbeddedServer<*, *>? {
        val candidate = embeddedServer(CIO, port = port, host = host) { linqModule(dependencies) }
        val started = CompletableDeferred<Unit>()
        thread(name = "linq-server-start", isDaemon = true) {
            try {
                candidate.start(wait = false)
                started.complete(Unit)
            } catch (e: Exception) {
                started.completeExceptionally(e)
            }
        }
        return try {
            started.await()
            candidate
        } catch (_: IOException) {
            runCatching { candidate.stop(0, 0) }
            null
        }
    }

    companion object {
        const val MAX_PORT_OFFSET = 20
        private const val STOP_GRACE_MILLIS = 500L
        private const val STOP_TIMEOUT_MILLIS = 2000L
        private const val TAG = "Server"
    }
}
