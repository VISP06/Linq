package com.vishruth.linq.platform.clipboard

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString

/**
 * Clipboard sequence number (cheap change detection), and best-effort detection of the Windows clipboard formats that password managers set:
 * `ExcludeClipboardContentFromMonitorProcessing` (any value) and `CanIncludeInClipboardHistory` with value 0.
 * Uses user32/kernel32 through JNA. If the native libraries cannot be loaded (not Windows), it reports
 * "not private".
 */
class WindowsPrivateClipboardDetector : PrivateClipboardDetector, ClipboardSequence {
    private interface User32 : Library {
        fun RegisterClipboardFormatW(name: WString): Int

        fun IsClipboardFormatAvailable(format: Int): Boolean

        fun OpenClipboard(owner: Pointer?): Boolean

        fun CloseClipboard(): Boolean

        fun GetClipboardData(format: Int): Pointer?

        fun GetClipboardSequenceNumber(): Int
    }

    private interface Kernel32 : Library {
        fun GlobalLock(memory: Pointer): Pointer?

        fun GlobalUnlock(memory: Pointer): Boolean

        fun GlobalSize(memory: Pointer): Long
    }

    private class Native32(val user32: User32, val kernel32: Kernel32, val excludeFormat: Int, val historyFormat: Int)

    private val native: Native32? by lazy {
        try {
            val user32 = Native.load("user32", User32::class.java)
            val kernel32 = Native.load("kernel32", Kernel32::class.java)
            Native32(
                user32,
                kernel32,
                user32.RegisterClipboardFormatW(WString(EXCLUDE_FORMAT)),
                user32.RegisterClipboardFormatW(WString(HISTORY_FORMAT)),
            )
        } catch (_: UnsatisfiedLinkError) {
            null
        } catch (_: LinkageError) {
            null
        }
    }

    /** True when the native calls are available (Windows). */
    val isAvailable: Boolean get() = native != null

    /** `GetClipboardSequenceNumber`: changes on every clipboard change. Null when unavailable (0 means no access). */
    override fun current(): Long? {
        val n = native ?: return null
        val value = n.user32.GetClipboardSequenceNumber()
        return if (value == 0) null else value.toLong() and 0xFFFFFFFFL
    }

    override fun isPrivate(): Boolean? {
        val n = native ?: return false
        if (n.excludeFormat != 0 && n.user32.IsClipboardFormatAvailable(n.excludeFormat)) return true
        if (n.historyFormat == 0 || !n.user32.IsClipboardFormatAvailable(n.historyFormat)) return false
        if (!n.user32.OpenClipboard(null)) return null
        try {
            val handle = n.user32.GetClipboardData(n.historyFormat) ?: return false
            if (n.kernel32.GlobalSize(handle) < Int.SIZE_BYTES) return false
            val data = n.kernel32.GlobalLock(handle) ?: return false
            try {
                return data.getInt(0) == 0
            } finally {
                n.kernel32.GlobalUnlock(handle)
            }
        } finally {
            n.user32.CloseClipboard()
        }
    }

    private companion object {
        const val EXCLUDE_FORMAT = "ExcludeClipboardContentFromMonitorProcessing"
        const val HISTORY_FORMAT = "CanIncludeInClipboardHistory"
    }
}
