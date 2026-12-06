package com.vishruth.linq.update

import com.vishruth.linq.net.client.platformHttpEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout

/** The update check gives up after this long (connect, silence and the whole request). */
const val UPDATE_TIMEOUT_MILLIS = 8_000L

/**
 * A minimal client used ONLY for the update check against the public GitHub API. Deliberately separate from
 * `linqHttpClient` (the paired laptop's client): no auth, no default headers, no cookies, no WebSockets, so the
 * pairing token can never reach it. Non-2xx answers are returned, not thrown, so rate limits can be told apart.
 */
fun updateHttpClient(engine: HttpClientEngine = platformHttpEngine()): HttpClient = HttpClient(engine) {
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = UPDATE_TIMEOUT_MILLIS
        socketTimeoutMillis = UPDATE_TIMEOUT_MILLIS
        requestTimeoutMillis = UPDATE_TIMEOUT_MILLIS
    }
}
