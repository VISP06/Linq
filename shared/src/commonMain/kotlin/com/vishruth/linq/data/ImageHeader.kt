package com.vishruth.linq.data

import kotlinx.io.Source

/** Image formats Linq accepts, with the MIME type and extension they are stored with. */
enum class ImageFormat(val mimeType: String, val extension: String) {
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg"),
    WEBP("image/webp", "webp"),
    GIF("image/gif", "gif"),
    BMP("image/bmp", "bmp"),
}

data class ImageInfo(val format: ImageFormat, val width: Int, val height: Int) {
    val pixels: Long get() = width.toLong() * height.toLong()
}

/**
 * Recognizes images by their magic bytes and reads the dimensions from the header only, without decoding
 * pixels (guard against decompression bombs). Works for PNG, JPEG, WebP, GIF and BMP.
 */
object ImageHeader {
    const val MAX_PIXELS = 100_000_000L
    private const val HEAD_BYTES = 32
    private const val MAX_JPEG_SCAN_BYTES = 32L * 1024 * 1024

    /** The format of an image starting with [head], or null if it is not one of the supported formats. */
    fun sniff(head: ByteArray): ImageFormat? = when {
        head.startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> ImageFormat.PNG
        head.startsWith(0xFF, 0xD8, 0xFF) -> ImageFormat.JPEG
        head.startsWithText(0, "GIF87a") || head.startsWithText(0, "GIF89a") -> ImageFormat.GIF
        head.startsWithText(0, "RIFF") && head.startsWithText(8, "WEBP") -> ImageFormat.WEBP
        head.startsWithText(0, "BM") && head.size >= 26 -> ImageFormat.BMP
        else -> null
    }

    /** Reads the format and size from the start of [source]. Consumes only header bytes. Null if unknown or broken. */
    fun read(source: Source): ImageInfo? {
        val head = source.peek().use { it.readHead() }
        val format = sniff(head) ?: return null
        val size = when (format) {
            ImageFormat.PNG -> head.takeIf { it.size >= 24 && it.startsWithText(12, "IHDR") }
                ?.let { it.intBe(16) to it.intBe(20) }
            ImageFormat.GIF -> head.takeIf { it.size >= 10 }?.let { it.shortLe(6) to it.shortLe(8) }
            ImageFormat.BMP -> bmpSize(head)
            ImageFormat.WEBP -> webpSize(head)
            ImageFormat.JPEG -> jpegSize(source)
        } ?: return null
        val (width, height) = size
        if (width <= 0 || height <= 0) return null
        return ImageInfo(format, width, height)
    }

    private fun bmpSize(head: ByteArray): Pair<Int, Int>? {
        val dibSize = head.intLe(14)
        return when {
            dibSize == 12 -> head.shortLe(18) to head.shortLe(20)
            dibSize >= 40 -> head.intLe(18) to kotlin.math.abs(head.intLe(22))
            else -> null
        }
    }

    private fun webpSize(head: ByteArray): Pair<Int, Int>? = when {
        head.size < 30 -> null
        head.startsWithText(12, "VP8X") -> (head.int24Le(24) + 1) to (head.int24Le(27) + 1)
        head.startsWithText(12, "VP8L") && head.u8(20) == 0x2F -> {
            val bits = head.u8(21) or (head.u8(22) shl 8) or (head.u8(23) shl 16) or (head.u8(24) shl 24)
            ((bits and 0x3FFF) + 1) to (((bits ushr 14) and 0x3FFF) + 1)
        }
        head.startsWithText(12, "VP8 ") && head.u8(23) == 0x9D && head.u8(24) == 0x01 && head.u8(25) == 0x2A ->
            (head.shortLe(26) and 0x3FFF) to (head.shortLe(28) and 0x3FFF)
        else -> null
    }

    /** Walks the JPEG segments up to the first start-of-frame marker. */
    private fun jpegSize(source: Source): Pair<Int, Int>? {
        source.skip(2)
        var scanned = 2L
        while (scanned < MAX_JPEG_SCAN_BYTES && source.request(2)) {
            if (source.readByte().toInt() and 0xFF != 0xFF) return null
            var marker = source.readByte().toInt() and 0xFF
            scanned += 2
            while (marker == 0xFF && source.request(1)) {
                marker = source.readByte().toInt() and 0xFF
                scanned++
            }
            if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) continue
            if (marker == 0xD9 || marker == 0xDA || !source.request(2)) return null
            val length = source.readShort().toInt() and 0xFFFF
            if (length < 2) return null
            if (marker in sofMarkers) {
                if (!source.request(5)) return null
                source.readByte()
                val height = source.readShort().toInt() and 0xFFFF
                val width = source.readShort().toInt() and 0xFFFF
                return width to height
            }
            if (!source.request(length - 2L)) return null
            source.skip(length - 2L)
            scanned += length
        }
        return null
    }

    private val sofMarkers = setOf(0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF)

    private fun Source.readHead(): ByteArray {
        val head = ByteArray(HEAD_BYTES)
        var length = 0
        while (length < HEAD_BYTES) {
            val read = readAtMostTo(head, length, HEAD_BYTES)
            if (read <= 0) break
            length += read
        }
        return head.copyOf(length)
    }

    private fun ByteArray.u8(index: Int): Int = this[index].toInt() and 0xFF

    private fun ByteArray.startsWith(vararg bytes: Int): Boolean =
        size >= bytes.size && bytes.indices.all { u8(it) == bytes[it] }

    private fun ByteArray.startsWithText(offset: Int, text: String): Boolean =
        size >= offset + text.length && text.indices.all { u8(offset + it) == text[it].code }

    private fun ByteArray.intBe(i: Int): Int = (u8(i) shl 24) or (u8(i + 1) shl 16) or (u8(i + 2) shl 8) or u8(i + 3)

    private fun ByteArray.intLe(i: Int): Int = u8(i) or (u8(i + 1) shl 8) or (u8(i + 2) shl 16) or (u8(i + 3) shl 24)

    private fun ByteArray.shortLe(i: Int): Int = u8(i) or (u8(i + 1) shl 8)

    private fun ByteArray.int24Le(i: Int): Int = u8(i) or (u8(i + 1) shl 8) or (u8(i + 2) shl 16)
}
