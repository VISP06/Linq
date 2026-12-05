package com.vishruth.linq.ui.today

import com.vishruth.linq.ui.Strings

internal fun UiMessage.text(): String = when (type) {
    MessageType.SAVED -> fileName?.let { Strings.savedFileTo(it, detail.orEmpty()) } ?: Strings.savedTo(detail.orEmpty())
    MessageType.NOTICE -> detail.orEmpty()
    else -> type.text()
}

internal fun MessageType.text(): String = when (this) {
    MessageType.COPIED -> Strings.COPIED
    MessageType.COPY_FAILED -> Strings.COPY_FAILED
    MessageType.OPEN_FAILED -> Strings.OPEN_FAILED
    MessageType.TEXT_TOO_LARGE -> Strings.TEXT_TOO_LARGE
    MessageType.DELETED -> Strings.DELETED
    MessageType.ERROR -> Strings.GENERIC_ERROR
    MessageType.IMAGE_COPIED -> Strings.IMAGE_COPIED
    MessageType.IMAGE_COPY_FAILED -> Strings.IMAGE_COPY_FAILED
    MessageType.SAVED -> Strings.savedTo("")
    MessageType.SAVE_FAILED -> Strings.SAVE_FAILED
    MessageType.SAVE_PERMISSION_DENIED -> Strings.SAVE_PERMISSION_DENIED
    MessageType.SAVE_ACCESS_DENIED -> Strings.SAVE_ACCESS_DENIED
    MessageType.SAVE_NO_SPACE -> Strings.SAVE_NO_SPACE
    MessageType.OPEN_FILE_NO_APP -> Strings.OPEN_FILE_NO_APP
    MessageType.OPEN_FILE_BLOCKED -> Strings.OPEN_FILE_BLOCKED
    MessageType.OPEN_FILE_FAILED -> Strings.OPEN_FILE_FAILED
    MessageType.NOTICE -> ""
}
