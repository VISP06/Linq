package com.vishruth.linq.platform.clipboard

import kotlin.test.Test
import kotlin.test.assertTrue

/** Only checks that the native calls load and run on Windows. It reads, never writes, the real clipboard. */
class WindowsPrivateClipboardDetectorTest {

    @Test
    fun loadsOnWindowsAndAnswersWithoutThrowing() {
        val detector = WindowsPrivateClipboardDetector()
        if (!System.getProperty("os.name").startsWith("Windows")) return
        assertTrue(detector.isAvailable)
        detector.isPrivate()
    }
}
