package com.vishruth.linq.data

import com.vishruth.linq.testing.TestImages
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.io.Buffer

class ImageHeaderTest {
    private fun read(bytes: ByteArray): ImageInfo? = ImageHeader.read(Buffer().apply { write(bytes) })

    private fun encode(format: String, width: Int, height: Int): ByteArray {
        val type = if (format == "png" || format == "gif") BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB
        val image = BufferedImage(width, height, type)
        return ByteArrayOutputStream().also { check(ImageIO.write(image, format, it)) { "no writer for $format" } }.toByteArray()
    }

    @Test
    fun readsPngJpegGifAndBmpWrittenByImageIo() {
        assertEquals(ImageInfo(ImageFormat.PNG, 321, 123), read(encode("png", 321, 123)))
        assertEquals(ImageInfo(ImageFormat.JPEG, 640, 480), read(encode("jpg", 640, 480)))
        assertEquals(ImageInfo(ImageFormat.GIF, 17, 9), read(encode("gif", 17, 9)))
        assertEquals(ImageInfo(ImageFormat.BMP, 33, 44), read(encode("bmp", 33, 44)))
    }

    @Test
    fun readsTheThreeWebpVariants() {
        fun riff(chunk: String, payload: ByteArray): ByteArray =
            "RIFF".encodeToByteArray() + byteArrayOf(0, 0, 0, 0) + "WEBP".encodeToByteArray() + chunk.encodeToByteArray() +
                byteArrayOf(0, 0, 0, 0) + payload
        val vp8x = riff("VP8X", byteArrayOf(0, 0, 0, 0, (1919 and 0xFF).toByte(), (1919 shr 8).toByte(), 0, (1079 and 0xFF).toByte(), (1079 shr 8).toByte(), 0))
        assertEquals(ImageInfo(ImageFormat.WEBP, 1920, 1080), read(vp8x))

        val w = 99
        val h = 49
        val bits = w or (h shl 14)
        val vp8l = riff("VP8L", byteArrayOf(0x2F, bits.toByte(), (bits shr 8).toByte(), (bits shr 16).toByte(), (bits shr 24).toByte(), 0, 0, 0, 0, 0))
        assertEquals(ImageInfo(ImageFormat.WEBP, 100, 50), read(vp8l))

        val vp8 = riff("VP8 ", byteArrayOf(0, 0, 0, 0x9D.toByte(), 0x01, 0x2A, (640 and 0xFF).toByte(), (640 shr 8).toByte(), (360 and 0xFF).toByte(), (360 shr 8).toByte()))
        assertEquals(ImageInfo(ImageFormat.WEBP, 640, 360), read(vp8))
    }

    @Test
    fun readsTheHeaderWithoutTheRestAndSpotsBombs() {
        val bomb = read(TestImages.pngHeader(15_000, 10_000))
        assertEquals(150_000_000L, bomb?.pixels)
        assertEquals(true, (bomb?.pixels ?: 0) > ImageHeader.MAX_PIXELS)
    }

    @Test
    fun rejectsNonImagesAndBrokenHeaders() {
        assertNull(read("hello world, not an image".encodeToByteArray()))
        assertNull(read(ByteArray(0)))
        assertNull(read(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
        assertNull(read(TestImages.pngHeader(0, 10)))
        assertNull(ImageHeader.sniff("%PDF-1.4".encodeToByteArray()))
    }

    @Test
    fun sniffsAllFormats() {
        assertEquals(ImageFormat.PNG, ImageHeader.sniff(encode("png", 2, 2)))
        assertEquals(ImageFormat.JPEG, ImageHeader.sniff(encode("jpg", 2, 2)))
        assertEquals(ImageFormat.GIF, ImageHeader.sniff(encode("gif", 2, 2)))
        assertEquals(ImageFormat.BMP, ImageHeader.sniff(encode("bmp", 2, 2)))
    }
}
