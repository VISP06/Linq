package com.vishruth.linq.platform.clipboard

/** The result of reading the system clipboard. Never carries anything but the text itself. */
sealed interface ClipboardRead {
    data class Text(val text: String) : ClipboardRead {
        override fun toString(): String = "Text(length=${text.length})"
    }

    /** No text on the clipboard (empty, an image, files, ...). */
    data object Empty : ClipboardRead

    /** Another process has the clipboard open right now. Try again later. */
    data object Busy : ClipboardRead

    /** The content is marked as private (for example by a password manager) and must not be captured. */
    data object Excluded : ClipboardRead

    data object Error : ClipboardRead
}

fun interface ClipboardSource {
    /** Reads the clipboard. Never throws. Call from a background thread. */
    fun readText(): ClipboardRead
}

fun interface ClipboardSink {
    /** Puts [text] on the clipboard. Returns false if the clipboard was busy or unavailable. Never throws. */
    fun writeText(text: String): Boolean
}
