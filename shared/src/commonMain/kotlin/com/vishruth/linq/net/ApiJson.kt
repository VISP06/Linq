package com.vishruth.linq.net

import kotlinx.serialization.json.Json

/** The JSON settings used by the server and the client. */
object ApiJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
}
