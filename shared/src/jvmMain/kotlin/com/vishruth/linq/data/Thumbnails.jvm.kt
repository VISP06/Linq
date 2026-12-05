package com.vishruth.linq.data

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.ImageReader

internal actual fun createThumbnail(absolutePath: String, maxPx: Int): ByteArray? {
    val file = File(absolutePath)
    val input = ImageIO.createImageInputStream(file) ?: return null
    input.use { stream ->
        val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: return null
        try {
            reader.setInput(stream, true, true)
            val decoded = readSubsampled(reader, maxPx) ?: return null
            return encodeJpeg(scaleToFit(decoded, maxPx))
        } catch (_: java.io.IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        } finally {
            reader.dispose()
        }
    }
}

private fun readSubsampled(reader: ImageReader, maxPx: Int): BufferedImage? {
    val width = reader.getWidth(0)
    val height = reader.getHeight(0)
    if (width <= 0 || height <= 0) return null
    val sample = maxOf(1, maxOf(width, height) / maxPx)
    val param = reader.defaultReadParam.apply { setSourceSubsampling(sample, sample, 0, 0) }
    return reader.read(0, param)
}

private fun scaleToFit(source: BufferedImage, maxPx: Int): BufferedImage {
    val longest = maxOf(source.width, source.height)
    if (longest <= maxPx) return source
    val ratio = maxPx.toDouble() / longest
    val width = maxOf(1, (source.width * ratio).toInt())
    val height = maxOf(1, (source.height * ratio).toInt())
    return onWhite(source, width, height)
}

/** Draws [source] scaled to [width] x [height] on an opaque white RGB image (JPEG has no alpha). */
private fun onWhite(source: BufferedImage, width: Int, height: Int): BufferedImage {
    val target = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = target.createGraphics()
    try {
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, width, height)
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        graphics.drawImage(source, 0, 0, width, height, null)
    } finally {
        graphics.dispose()
    }
    return target
}

private fun encodeJpeg(image: BufferedImage): ByteArray? {
    val rgb = if (image.type == BufferedImage.TYPE_INT_RGB) image else onWhite(image, image.width, image.height)
    val writer = ImageIO.getImageWritersByFormatName("jpeg").asSequence().firstOrNull() ?: return null
    val output = ByteArrayOutputStream()
    try {
        ImageIO.createImageOutputStream(output).use { stream ->
            writer.output = stream
            val param = writer.defaultWriteParam.apply {
                compressionMode = ImageWriteParam.MODE_EXPLICIT
                compressionQuality = THUMBNAIL_JPEG_QUALITY / 100f
            }
            writer.write(null, IIOImage(rgb, null, null), param)
        }
    } finally {
        writer.dispose()
    }
    return output.toByteArray()
}
