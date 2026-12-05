package com.vishruth.linq.testing

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import javax.imageio.ImageIO
import kotlin.random.Random

/** Small images and byte patterns generated in code for tests. */
object TestImages {
    fun png(width: Int = 64, height: Int = 48, seed: Int = 1): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val random = Random(seed)
        for (y in 0 until height) for (x in 0 until width) image.setRGB(x, y, random.nextInt())
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    /** A valid PNG signature and IHDR that claims [width] x [height], followed by [padTo] bytes of junk. */
    fun pngHeader(width: Int, height: Int, padTo: Int = 64): ByteArray {
        val bytes = ByteArray(maxOf(padTo, 33))
        val head = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52)
        head.copyInto(bytes)
        writeIntBe(bytes, 16, width)
        writeIntBe(bytes, 20, height)
        return bytes
    }

    /** A PNG header followed by random bytes, for big-transfer tests (never decoded). */
    fun bigPngLike(size: Int, seed: Int = 7): ByteArray {
        val bytes = Random(seed).nextBytes(size)
        pngHeader(1000, 1000, padTo = 33).copyInto(bytes)
        return bytes
    }

    /** "%PDF-1.7" followed by random bytes: a FILE payload that is not an image. */
    fun pseudoPdf(size: Int, seed: Int = 11): ByteArray {
        val bytes = Random(seed).nextBytes(size)
        "%PDF-1.7\n".encodeToByteArray().copyInto(bytes, endIndex = minOf(9, size))
        return bytes
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun writeIntBe(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }
}
