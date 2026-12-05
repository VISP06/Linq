package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.Constants
import com.vishruth.linq.data.ImageHeader
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.imageio.ImageIO

/** Converting, hashing and encoding clipboard images. Only one decoded image is handled at a time. */
object ClipboardImages {
    /** SHA-256 over the width, height and ARGB pixels, row by row (re-encoding the same pixels gives the same hash). */
    fun pixelHash(image: BufferedImage): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(ByteBuffer.allocate(Int.SIZE_BYTES * 2).putInt(image.width).putInt(image.height).array())
        val row = IntArray(image.width)
        val bytes = ByteBuffer.allocate(image.width * Int.SIZE_BYTES)
        for (y in 0 until image.height) {
            image.getRGB(0, y, image.width, 1, row, 0, image.width)
            bytes.clear()
            bytes.asIntBuffer().put(row)
            digest.update(bytes.array())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** A hash for an image too big to read pixel by pixel: its size only. */
    fun sizeHash(width: Int, height: Int): String = "size:${width}x$height"

    /** An ARGB [BufferedImage] for any loaded AWT image (alpha kept), or null if it has no size. */
    fun toBufferedImage(image: Image): BufferedImage? {
        if (image is BufferedImage && image.type == BufferedImage.TYPE_INT_ARGB) return image
        val width = image.getWidth(null)
        val height = image.getHeight(null)
        if (width <= 0 || height <= 0) return null
        val argb = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = argb.createGraphics()
        try {
            graphics.drawImage(image, 0, 0, null)
        } finally {
            graphics.dispose()
        }
        return argb
    }

    /** Hashes and PNG-encodes a clipboard image, applying the 100 megapixel and 25 MB limits. */
    fun encode(image: Image): ClipboardRead {
        val width = image.getWidth(null)
        val height = image.getHeight(null)
        if (width <= 0 || height <= 0) return ClipboardRead.Empty
        val pixels = width.toLong() * height
        if (pixels > ImageHeader.MAX_PIXELS) return ClipboardRead.ImageTooLarge(sizeHash(width, height), pixels, null)
        val argb = toBufferedImage(image) ?: return ClipboardRead.Empty
        val hash = pixelHash(argb)
        val png = ByteArrayOutputStream().also { if (!ImageIO.write(argb, "png", it)) return ClipboardRead.Error }.toByteArray()
        if (png.size > Constants.MAX_FILE_BYTES) return ClipboardRead.ImageTooLarge(hash, pixels, png.size.toLong())
        return ClipboardRead.Image(png, hash, width, height)
    }

    /** Decodes a stored image file (full size, for writing to the clipboard). Null if it cannot be read. */
    fun decode(input: InputStream): BufferedImage? = try {
        ImageIO.read(input)?.let { toBufferedImage(it) }
    } catch (_: IOException) {
        null
    }
}
