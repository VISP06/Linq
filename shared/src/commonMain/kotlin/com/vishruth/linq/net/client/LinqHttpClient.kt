package com.vishruth.linq.net.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout

const val CONNECT_TIMEOUT_MILLIS = 4_000L
const val REQUEST_TIMEOUT_MILLIS = 8_000L

/** The engine of this platform: OkHttp on Android, CIO on the JVM desktop. */
expect fun platformHttpEngine(): HttpClientEngine

/**
 * An [HttpClient] configured for the Linq API: short timeouts, no redirects, and non-2xx answers returned
 * as responses (so error bodies can be read) instead of thrown.
 */
fun linqHttpClient(engine: HttpClientEngine = platformHttpEngine()): HttpClient = HttpClient(engine) {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
        requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
    }
}
