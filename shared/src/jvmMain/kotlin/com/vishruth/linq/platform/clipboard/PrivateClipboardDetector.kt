package com.vishruth.linq.platform.clipboard

/** Tells whether the current clipboard content is marked as private (not to be captured or synced). */
fun interface PrivateClipboardDetector {
    /** True if private, false if not, null if it cannot tell right now (the clipboard is busy). */
    fun isPrivate(): Boolean?
}
