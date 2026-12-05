package com.vishruth.linq.ui.pairing

import com.vishruth.linq.net.client.AddressError
import com.vishruth.linq.net.client.ApiError
import com.vishruth.linq.ui.Strings

/** Plain-language text for every [ApiError]. [lockedSecondsLeft] feeds the live lockout countdown. */
fun ApiError.text(lockedSecondsLeft: Int = 0): String = when (this) {
    ApiError.Unreachable -> Strings.ERROR_UNREACHABLE
    ApiError.Timeout -> Strings.ERROR_TIMEOUT
    ApiError.WrongPin -> Strings.ERROR_WRONG_PIN
    ApiError.PinExpired -> Strings.ERROR_PIN_EXPIRED
    is ApiError.LockedOut -> Strings.lockedOut(lockedSecondsLeft.takeIf { it > 0 } ?: retryAfterSeconds)
    ApiError.Unauthorized -> Strings.ERROR_UNAUTHORIZED
    is ApiError.RateLimited -> Strings.ERROR_RATE_LIMITED
    ApiError.NotLinq -> Strings.ERROR_NOT_LINQ
    is ApiError.Server -> Strings.ERROR_SERVER
    ApiError.Unknown -> Strings.ERROR_UNKNOWN
}

fun AddressError.text(): String = when (this) {
    AddressError.BLANK -> Strings.ADDRESS_BLANK
    AddressError.INVALID_HOST -> Strings.ADDRESS_INVALID
    AddressError.INVALID_PORT -> Strings.PORT_INVALID
    AddressError.UNSUPPORTED_SCHEME -> Strings.ADDRESS_SCHEME
}
