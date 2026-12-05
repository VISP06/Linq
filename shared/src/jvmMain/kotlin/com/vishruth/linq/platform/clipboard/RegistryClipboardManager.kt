package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.platform.ClipboardManager

/** The UI's Copy button on the desktop: writes through [sink] and records the text so it is not captured again. */
class RegistryClipboardManager(
    private val sink: ClipboardSink,
    private val registry: OwnWriteRegistry,
) : ClipboardManager {
    override fun copyText(text: String): Boolean {
        registry.record(text)
        return sink.writeText(text)
    }
}
