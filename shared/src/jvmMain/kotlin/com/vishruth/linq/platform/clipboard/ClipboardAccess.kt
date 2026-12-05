package com.vishruth.linq.platform.clipboard

import java.awt.image.BufferedImage

/** The result of reading the system clipboard. `toString` never shows the content. */
sealed interface ClipboardRead {
    data class Text(val text: String) : ClipboardRead {
        override fun toString(): String = "Text(length=${text.length})"
    }

    /** An image (and no non-blank text), already encoded as PNG. [pixelHash] identifies the pixels, not the bytes. */
    class Image(val png: ByteArray, val pixelHash: String, val width: Int, val height: Int) : ClipboardRead {
        override fun toString(): String = "Image(${width}x$height, ${png.size} bytes)"
    }

    /** An image over the limits (100 megapixels, or a PNG over 25 MB). [pngBytes] is null when it was not encoded. */
    data class ImageTooLarge(val pixelHash: String, val pixels: Long, val pngBytes: Long?) : ClipboardRead

    /** No text or image on the clipboard (empty, files, other formats). */
    data object Empty : ClipboardRead

    /** Another process has the clipboard open right now. Try again later. */
    data object Busy : ClipboardRead

    /** The content is marked as private (for example by a password manager) and must not be captured. */
    data object Excluded : ClipboardRead

    data object Error : ClipboardRead
}

fun interface ClipboardSource {
    /** Reads the clipboard. Never throws. Call from a background thread. */
    fun read(): ClipboardRead
}

interface ClipboardSink {
    /** Puts [text] on the clipboard. Returns false if the clipboard was busy or unavailable. Never throws. */
    fun writeText(text: String): Boolean

    /** Puts [image] on the clipboard as an image. Returns false if the clipboard was busy or unavailable. */
    fun writeImage(image: BufferedImage): Boolean
}

/** A number that changes whenever the clipboard content changes, or null if it cannot be read. */
fun interface ClipboardSequence {
    fun current(): Long?
}
