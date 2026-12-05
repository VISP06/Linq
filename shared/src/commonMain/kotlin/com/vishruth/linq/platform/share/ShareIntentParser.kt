package com.vishruth.linq.platform.share

import com.vishruth.linq.core.Constants
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector

/** The parts of an Android share intent that matter, without Android classes. */
data class ShareRequest(
    val action: String?,
    val mimeType: String?,
    val texts: List<String>,
    val hasStream: Boolean,
) {
    override fun toString(): String = "ShareRequest(action=$action, mimeType=$mimeType, texts=${texts.size}, hasStream=$hasStream)"
}

data class SharedText(val text: String, val type: ItemType)

sealed interface ShareParseResult {
    /** One item per non-blank shared text, trimmed, with links detected. */
    data class Texts(val items: List<SharedText>) : ShareParseResult

    /** Only blank text was shared. */
    data object Blank : ShareParseResult

    /** A shared text is over the 1 MB limit. Nothing is saved. */
    data object TooLarge : ShareParseResult

    /** An image or file was shared. Supported from M8/M9. */
    data object FilesNotSupported : ShareParseResult

    /** Not a share intent. */
    data object Unsupported : ShareParseResult
}

object ShareIntentParser {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"

    fun parse(request: ShareRequest): ShareParseResult {
        if (request.action != ACTION_SEND && request.action != ACTION_SEND_MULTIPLE) return ShareParseResult.Unsupported
        val isText = request.mimeType?.lowercase()?.startsWith("text/") == true
        if (request.hasStream || !isText) return ShareParseResult.FilesNotSupported
        val texts = request.texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (texts.isEmpty()) return ShareParseResult.Blank
        if (texts.any { it.encodeToByteArray().size > Constants.MAX_TEXT_BYTES }) return ShareParseResult.TooLarge
        return ShareParseResult.Texts(texts.map { SharedText(it, LinkDetector.typeOf(it)) })
    }
}
