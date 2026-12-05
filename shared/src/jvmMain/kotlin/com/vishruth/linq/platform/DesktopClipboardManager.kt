package com.vishruth.linq.platform

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

class DesktopClipboardManager : ClipboardManager {
    override fun copyText(text: String): Boolean = try {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        true
    } catch (_: IllegalStateException) {
        false
    } catch (_: java.awt.HeadlessException) {
        false
    }
}
