package com.vishruth.linq.net.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.WebSockets
import kotlin.time.Duration.Companion.seconds

const val CONNECT_TIMEOUT_MILLIS = 4_000L
const val REQUEST_TIMEOUT_MILLIS = 8_000L

/** File transfers: no total time limit, but no data for this long ends the transfer. */
const val FILE_SOCKET_TIMEOUT_MILLIS = 30_000L

/**
 * WebSocket ping interval. A connection that misses the pong is closed, which detects half-open sockets.
 * No client-side max frame size: the OkHttp engine (Android) rejects every WebSocket when one is set. The server
 * enforces its own 2 MB frame limit, and only the paired laptop sends frames to the phone.
 */
val WS_PING_INTERVAL = 15.seconds

/** The engine of this platform: OkHttp on Android, CIO on the JVM desktop. */
expect fun platformHttpEngine(): HttpClientEngine

/**
 * An [HttpClient] configured for the Linq API: short timeouts, no redirects, WebSockets with pings, and non-2xx
 * answers returned as responses (so error bodies can be read) instead of thrown. The request timeout does not
 * apply to the long-lived WebSocket.
 */
fun linqHttpClient(engine: HttpClientEngine = platformHttpEngine()): HttpClient = HttpClient(engine) {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
        requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
    }
    install(WebSockets) {
        pingIntervalMillis = WS_PING_INTERVAL.inWholeMilliseconds
    }
}
