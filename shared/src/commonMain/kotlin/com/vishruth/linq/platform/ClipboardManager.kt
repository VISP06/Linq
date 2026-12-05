package com.vishruth.linq.platform

/** Text clipboard of the host platform. Implementations are created by the app shell. */
interface ClipboardManager {
    /** Puts [text] on the system clipboard. Returns false if the platform refused. */
    fun copyText(text: String): Boolean
}
