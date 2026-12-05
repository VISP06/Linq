package com.vishruth.linq.net.server

import com.vishruth.linq.core.Constants
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ErrorCodes
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentLength
import io.ktor.server.request.receiveChannel
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException

/**
 * Reads a JSON body of at most [maxBytes] without ever holding more than that in memory.
 * Throws [ApiException] with 413 `payload_too_large` or 400 `bad_request`.
 */
suspend fun <T> ApplicationCall.receiveLimitedJson(
    serializer: DeserializationStrategy<T>,
    maxBytes: Long = Constants.MAX_JSON_BYTES,
): T {
    val declared = request.contentLength()
    if (declared != null && declared > maxBytes) throw tooLarge()
    val bytes = receiveChannel().readBuffer(maxBytes + 1).readByteArray()
    if (bytes.size > maxBytes) throw tooLarge()
    return try {
        ApiJson.json.decodeFromString(serializer, bytes.decodeToString())
    } catch (_: SerializationException) {
        throw ApiException(HttpStatusCode.BadRequest, ErrorCodes.BAD_REQUEST)
    } catch (_: IllegalArgumentException) {
        throw ApiException(HttpStatusCode.BadRequest, ErrorCodes.BAD_REQUEST)
    }
}

private fun tooLarge() = ApiException(HttpStatusCode.PayloadTooLarge, ErrorCodes.PAYLOAD_TOO_LARGE)
