package com.vishruth.linq.platform.windows

import com.sun.jna.Native
import com.sun.jna.Pointer
import java.awt.HeadlessException
import java.awt.Window

/** True on Windows, where the native dialogs exist. */
internal val isWindows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows")

/** The HWND of [window] so a native dialog can be modal to it, or null when it has none (not shown yet, headless). */
internal fun windowHandle(window: Window?): Pointer? {
    if (window == null || !window.isDisplayable) return null
    return try {
        Native.getWindowPointer(window)
    } catch (_: HeadlessException) {
        null
    } catch (_: UnsatisfiedLinkError) {
        null
    } catch (_: IllegalStateException) {
        null
    }
}