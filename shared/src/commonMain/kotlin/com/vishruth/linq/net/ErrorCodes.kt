package com.vishruth.linq.net

/** Values of [ErrorResponse.error]. They are part of the protocol and must not change. */
object ErrorCodes {
    const val WRONG_PIN = "wrong_pin"
    const val PIN_EXPIRED = "pin_expired"
    const val LOCKED_OUT = "locked_out"
    const val UNAUTHORIZED = "unauthorized"
    const val FORBIDDEN_NETWORK = "forbidden_network"
    const val PAYLOAD_TOO_LARGE = "payload_too_large"
    const val BAD_REQUEST = "bad_request"
    const val UNSUPPORTED_TYPE = "unsupported_type"
    const val UNSUPPORTED_MEDIA_TYPE = "unsupported_media_type"
    const val FILE_TOO_LARGE = "file_too_large"
    const val INCOMPLETE_UPLOAD = "incomplete_upload"
    const val EMPTY_FILE = "empty_file"
    const val INSUFFICIENT_STORAGE = "insufficient_storage"
    const val GONE = "gone"
    const val RATE_LIMITED = "rate_limited"
    const val NOT_FOUND = "not_found"
    const val INTERNAL_ERROR = "internal_error"
}
