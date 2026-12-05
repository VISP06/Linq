package com.vishruth.linq.data

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import javax.imageio.ImageReader

internal actual fun createThumbnail(absolutePath: String, maxPx: Int): ByteArray? {
    val file = File(absolutePath)
    val input = ImageIO.createImageInputStream(file) ?: return null
    input.use { stream ->
        val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: return null
        try {
            reader.setInput(stream, true, true)
            val decoded = readSubsampled(reader, maxPx) ?: return null
            val scaled = scaleToFit(decoded, maxPx)
            val output = ByteArrayOutputStream()
            return if (ImageIO.write(scaled, "png", output)) output.toByteArray() else null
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
    val target = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val graphics = target.createGraphics()
    try {
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        graphics.drawImage(source, 0, 0, width, height, null)
    } finally {
        graphics.dispose()
    }
    return target
}
