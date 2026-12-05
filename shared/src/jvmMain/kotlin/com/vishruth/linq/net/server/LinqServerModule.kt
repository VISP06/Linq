package com.vishruth.linq.net.server

import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.warn
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairRequest
import com.vishruth.linq.net.PairResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import kotlin.time.Duration.Companion.seconds

private const val AUTH_PROVIDER = "linq-bearer"
private const val MAX_DEVICE_ID_LENGTH = 64
private const val MAX_DEVICE_NAME_LENGTH = 64
private val deviceIdPattern = Regex("[A-Za-z0-9._-]{1,$MAX_DEVICE_ID_LENGTH}")
private val pinPattern = Regex("[0-9]{${PairingManager.PIN_LENGTH}}")
private val WS_PING_PERIOD = 15.seconds
private val WS_TIMEOUT = 30.seconds
private const val WS_MAX_FRAME_BYTES = 2L * 1024 * 1024

/** Installs the Linq HTTP API (`/api/v1`) with all of its security plugins. */
fun Application.linqModule(deps: ServerDependencies) {
    install(ContentNegotiation) { json(ApiJson.json) }
    installErrorHandling(deps)
    install(NetworkGuard) { isAllowed = deps.isAddressAllowed }
    install(WebSockets) {
        pingPeriod = WS_PING_PERIOD
        timeout = WS_TIMEOUT
        maxFrameSize = WS_MAX_FRAME_BYTES
        masking = false
    }

    val authenticator = TokenAuthenticator(deps.devices, deps.clock)
    install(Authentication) {
        bearer(AUTH_PROVIDER) {
            authenticate { credential -> authenticator.authenticate(credential.token) }
        }
    }

    routing {
        get(ApiPaths.HEALTH) {
            call.respond(HealthResponse(version = Constants.APP_VERSION, deviceName = deps.deviceName(), serverId = deps.serverId()))
        }
        post(ApiPaths.PAIR) { handlePair(deps) }
        verifyRoute(deps)
        authenticate(AUTH_PROVIDER) {
            get(ApiPaths.ME) {
                val principal = call.principal<DevicePrincipal>() ?: throw unauthorized()
                call.respond(MeResponse(serverDeviceName = deps.deviceName(), deviceId = principal.deviceId))
            }
            delete(ApiPaths.PAIR) {
                val principal = call.principal<DevicePrincipal>() ?: throw unauthorized()
                deps.devices.remove(principal.deviceId)
                deps.connectedPhones.revoke(principal.deviceId)
                call.respond(HttpStatusCode.NoContent)
            }
            itemRoutes(deps)
            fileRoutes(deps)
            eventSocket(deps)
        }
    }
}

private fun Application.installErrorHandling(deps: ServerDependencies) {
    install(StatusPages) {
        exception<ApiException> { call, cause ->
            cause.retryAfterSeconds?.let { call.response.header(HttpHeaders.RetryAfter, it.toString()) }
            call.respond(cause.status, ErrorResponse(cause.code, cause.retryAfterSeconds))
        }
        exception<Throwable> { call, cause ->
            deps.logger.warn("Server", "Unhandled ${cause::class.simpleName} while serving a request")
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse(ErrorCodes.INTERNAL_ERROR))
        }
        status(HttpStatusCode.Unauthorized) { call, _ ->
            call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorCodes.UNAUTHORIZED))
        }
        status(HttpStatusCode.NotFound) { call, _ ->
            call.respond(HttpStatusCode.NotFound, ErrorResponse(ErrorCodes.NOT_FOUND))
        }
        status(HttpStatusCode.MethodNotAllowed) { call, _ ->
            call.respond(HttpStatusCode.MethodNotAllowed, ErrorResponse(ErrorCodes.BAD_REQUEST))
        }
    }
}

private suspend fun RoutingContext.handlePair(deps: ServerDependencies) {
    deps.pairRateLimiter.tryAcquire(call.request.origin.remoteAddress)?.let {
        throw ApiException(HttpStatusCode.TooManyRequests, ErrorCodes.RATE_LIMITED, it)
    }
    val request = call.receiveLimitedJson(PairRequest.serializer())
    val deviceName = request.validated()
    when (val result = deps.pairing.pair(request.pin, request.deviceId, deviceName)) {
        is PairResult.Success -> {
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respond(PairResponse(token = result.token, serverDeviceName = deps.deviceName()))
        }
        PairResult.WrongPin -> throw ApiException(HttpStatusCode.Forbidden, ErrorCodes.WRONG_PIN)
        PairResult.PinExpired -> throw ApiException(HttpStatusCode.Gone, ErrorCodes.PIN_EXPIRED)
        is PairResult.LockedOut ->
            throw ApiException(HttpStatusCode.TooManyRequests, ErrorCodes.LOCKED_OUT, result.retryAfterSeconds)
    }
}

/** Returns the trimmed device name, or throws 400 when a field is malformed. */
private fun PairRequest.validated(): String {
    val name = deviceName.trim()
    val valid = pinPattern.matches(pin) &&
        deviceIdPattern.matches(deviceId) &&
        name.isNotEmpty() &&
        name.length <= MAX_DEVICE_NAME_LENGTH &&
        name.none { it.isISOControl() }
    if (!valid) throw ApiException(HttpStatusCode.BadRequest, ErrorCodes.BAD_REQUEST)
    return name
}

private fun unauthorized() = ApiException(HttpStatusCode.Unauthorized, ErrorCodes.UNAUTHORIZED)
