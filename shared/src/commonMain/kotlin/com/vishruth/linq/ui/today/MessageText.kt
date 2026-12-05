package com.vishruth.linq.ui.today

import com.vishruth.linq.ui.Strings

internal fun MessageType.text(): String = when (this) {
    MessageType.COPIED -> Strings.COPIED
    MessageType.COPY_FAILED -> Strings.COPY_FAILED
    MessageType.OPEN_FAILED -> Strings.OPEN_FAILED
    MessageType.TEXT_TOO_LARGE -> Strings.TEXT_TOO_LARGE
    MessageType.DELETED -> Strings.DELETED
    MessageType.ERROR -> Strings.GENERIC_ERROR
}
