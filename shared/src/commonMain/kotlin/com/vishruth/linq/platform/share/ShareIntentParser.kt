package com.vishruth.linq.platform.share

import com.vishruth.linq.core.Constants
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector

/**
 * One shared content URI with the MIME type and display name the content resolver reported for it (null when
 * unknown).
 */
data class SharedStream(val uri: String, val mimeType: String?, val displayName: String? = null) {
    override fun toString(): String = "SharedStream(mimeType=$mimeType)"
}

/** The parts of an Android share intent that matter, without Android classes. */
data class ShareRequest(
    val action: String?,
    val mimeType: String?,
    val texts: List<String>,
    val streams: List<SharedStream> = emptyList(),
) {
    override fun toString(): String =
        "ShareRequest(action=$action, mimeType=$mimeType, texts=${texts.size}, streams=${streams.size})"
}

data class SharedText(val text: String, val type: ItemType)

sealed interface ShareParseResult {
    /** One item per non-blank shared text, trimmed, with links detected. */
    data class Texts(val items: List<SharedText>) : ShareParseResult

    /**
     * One or more images or files (any type; each is classified by its bytes when imported), in the order they were
     * shared, plus the texts that came along as their own items.
     */
    data class Streams(val streams: List<SharedStream>, val texts: List<SharedText> = emptyList()) : ShareParseResult

    /** Only blank text (or nothing at all) was shared. */
    data object Blank : ShareParseResult

    /** A shared text is over the 1 MB limit. Nothing is saved. */
    data object TooLarge : ShareParseResult

    /** Not a share intent. */
    data object Unsupported : ShareParseResult
}

object ShareIntentParser {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"

    /**
     * Streams of any type are accepted. Text that comes with streams is kept as a separate item, unless it only
     * repeats a stream's URI or file name (many apps put that into `EXTRA_TEXT`) or is over 1 MB.
     */
    fun parse(request: ShareRequest): ShareParseResult {
        if (request.action != ACTION_SEND && request.action != ACTION_SEND_MULTIPLE) return ShareParseResult.Unsupported
        val texts = request.texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (request.streams.isNotEmpty()) {
            val streams = request.streams.distinctBy { it.uri }
            val echoes = streams.flatMap { listOfNotNull(it.uri, it.displayName?.trim()) }.toSet()
            val extra = texts.filter { it !in echoes && it.encodeToByteArray().size <= Constants.MAX_TEXT_BYTES }
            return ShareParseResult.Streams(streams, extra.map { SharedText(it, LinkDetector.typeOf(it)) })
        }
        if (texts.isEmpty()) return ShareParseResult.Blank
        if (texts.any { it.encodeToByteArray().size > Constants.MAX_TEXT_BYTES }) return ShareParseResult.TooLarge
        return ShareParseResult.Texts(texts.map { SharedText(it, LinkDetector.typeOf(it)) })
    }
}
