package com.vishruth.linq.ui

import com.vishruth.linq.net.ConnectionError

/** Why the phone is not connected, in words (Settings and the Today banner). */
internal fun ConnectionError.text(): String = when (this) {
    ConnectionError.HOST_UNREACHABLE -> Strings.ERROR_HOST_UNREACHABLE
    ConnectionError.WRONG_SERVER -> Strings.ERROR_WRONG_SERVER
    ConnectionError.NETWORK_LOST -> Strings.ERROR_NETWORK_LOST
    ConnectionError.NOT_PAIRED -> Strings.ERROR_NOT_PAIRED
}