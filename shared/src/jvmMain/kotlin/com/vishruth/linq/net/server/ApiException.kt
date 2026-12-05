package com.vishruth.linq.net.server

import io.ktor.http.HttpStatusCode

/** Thrown by routes to answer with a JSON `ErrorResponse`. The message is the error code, so it is safe to log. */
class ApiException(
    val status: HttpStatusCode,
    val code: String,
    val retryAfterSeconds: Int? = null,
) : RuntimeException(code)
