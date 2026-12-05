package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult

/** Why a call to the laptop failed. Messages are fixed codes, so they are safe to log. */
sealed class ApiError(code: String) : AppError(code) {
    /** The laptop could not be reached (connection refused, no route, unknown host). */
    data object Unreachable : ApiError("unreachable")

    data object Timeout : ApiError("timeout")

    data object WrongPin : ApiError("wrong_pin")

    data object PinExpired : ApiError("pin_expired")

    data class LockedOut(val retryAfterSeconds: Int) : ApiError("locked_out")

    /** The token is missing, wrong or was revoked by the laptop. */
    data object Unauthorized : ApiError("unauthorized")

    data class RateLimited(val retryAfterSeconds: Int?) : ApiError("rate_limited")

    /** Something answered, but it is not a Linq server. */
    data object NotLinq : ApiError("not_linq")

    /** The server answered with another error code from the protocol. */
    data class Server(val code: String) : ApiError("server")

    data object Unknown : ApiError("unknown")
}

/** The [ApiError] of a failed result, or [ApiError.Unknown] for any other failure. Null on success. */
fun AppResult<*>.apiErrorOrNull(): ApiError? = when (this) {
    is AppResult.Success -> null
    is AppResult.Failure -> error as? ApiError ?: ApiError.Unknown
}
