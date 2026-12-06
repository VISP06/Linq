package com.vishruth.linq.core

object Constants {
    const val APP_NAME = "Linq"
    /** Must equal `linq.version` in gradle.properties (AppVersionTest checks it). */
    const val APP_VERSION = "1.0.1"
    const val DEFAULT_PORT = 48721
    const val EMULATOR_HOST_HINT = "10.0.2.2"
    const val API_PREFIX = "/api/v1"
    const val MAX_JSON_BYTES = 1L * 1024 * 1024
    const val MAX_TEXT_BYTES = 1L * 1024 * 1024

    /** Body limit of `POST /items`: a 1 MB text plus JSON escaping and the other fields. */
    const val MAX_ITEM_JSON_BYTES = 2L * 1024 * 1024 + 64 * 1024
    const val MAX_DEVICE_NAME_LENGTH = 40
    const val MAX_FILE_BYTES = 25L * 1024 * 1024
}
