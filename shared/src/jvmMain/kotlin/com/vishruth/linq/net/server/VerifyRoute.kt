package com.vishruth.linq.net.server

import com.vishruth.linq.core.secureRandomBytes
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ServerProof
import com.vishruth.linq.net.VerifyResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.origin
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

private val verifyDeviceIdPattern = Regex("[A-Za-z0-9._-]{1,64}")

/**
 * `GET /verify?nonce=...` with `X-Linq-Device-Id`: unauthenticated, rate limited per IP. Proves to a phone that
 * this is the laptop it paired with, before the phone sends its token: the answer is HMAC-SHA256 of the nonce,
 * keyed with the stored token hash of that device. An unknown (or unpaired) device gets `404 not_found` after the
 * same HMAC work with a throwaway key, so the timing says little about which devices exist. Nonce and proof are
 * never logged.
 */
fun Route.verifyRoute(deps: ServerDependencies) {
    get(ApiPaths.VERIFY) {
        deps.verifyRateLimiter.tryAcquire(call.request.origin.remoteAddress)?.let {
            throw ApiException(HttpStatusCode.TooManyRequests, ErrorCodes.RATE_LIMITED, it)
        }
        val nonce = call.request.queryParameters[ApiPaths.PARAM_NONCE]?.let(ServerProof::decode)
            ?.takeIf { it.size in ServerProof.MIN_NONCE_BYTES..ServerProof.MAX_NONCE_BYTES }
            ?: throw badRequest()
        val deviceId = call.request.headers[ApiPaths.HEADER_DEVICE_ID]?.takeIf { verifyDeviceIdPattern.matches(it) }
            ?: throw badRequest()
        val device = deps.devices.getAll().firstOrNull { it.deviceId == deviceId }
        val key = device?.tokenHash?.let(ServerProof::hexToBytes)
        val proof = ServerProof.proof(key ?: secureRandomBytes(KEY_BYTES), nonce)
        if (key == null) throw ApiException(HttpStatusCode.NotFound, ErrorCodes.NOT_FOUND)
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond(VerifyResponse(ServerProof.encode(proof)))
    }
}

private const val KEY_BYTES = 32
