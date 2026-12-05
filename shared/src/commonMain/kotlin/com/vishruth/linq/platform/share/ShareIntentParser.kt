package com.vishruth.linq.platform.share

import com.vishruth.linq.core.Constants
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector

/** One shared content URI and the MIME type the content resolver reported for it (null when unknown). */
data class SharedStream(val uri: String, val mimeType: String?) {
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

    /** One or more images, in the order they were shared. */
    data class Images(val streams: List<SharedStream>) : ShareParseResult

    /** Only blank text (or no stream at all) was shared. */
    data object Blank : ShareParseResult

    /** A shared text is over the 1 MB limit. Nothing is saved. */
    data object TooLarge : ShareParseResult

    /** A non-image file was shared. Supported from M9. */
    data object FilesNotSupported : ShareParseResult

    /** Not a share intent. */
    data object Unsupported : ShareParseResult
}

object ShareIntentParser {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"

    /**
     * Streams win over text: a caption sent along with images is ignored. A share is treated as images only when
     * every stream is an image, judged by the resolver's type first and the intent's type otherwise (the file
     * itself is checked again by its bytes when it is imported).
     */
    fun parse(request: ShareRequest): ShareParseResult {
        if (request.action != ACTION_SEND && request.action != ACTION_SEND_MULTIPLE) return ShareParseResult.Unsupported
        if (request.streams.isNotEmpty()) return parseStreams(request)
        if (isImage(request.mimeType)) return ShareParseResult.Blank
        val isText = request.mimeType?.lowercase()?.startsWith("text/") == true
        if (!isText) return ShareParseResult.FilesNotSupported
        val texts = request.texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (texts.isEmpty()) return ShareParseResult.Blank
        if (texts.any { it.encodeToByteArray().size > Constants.MAX_TEXT_BYTES }) return ShareParseResult.TooLarge
        return ShareParseResult.Texts(texts.map { SharedText(it, LinkDetector.typeOf(it)) })
    }

    private fun parseStreams(request: ShareRequest): ShareParseResult {
        val allImages = request.streams.all { isImage(it.mimeType ?: request.mimeType) }
        return if (allImages) ShareParseResult.Images(request.streams.distinctBy { it.uri }) else ShareParseResult.FilesNotSupported
    }

    private fun isImage(mimeType: String?): Boolean = mimeType?.trim()?.lowercase()?.startsWith("image/") == true
}
