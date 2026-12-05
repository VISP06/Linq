package com.vishruth.linq.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import java.io.ByteArrayOutputStream

internal actual fun createThumbnail(absolutePath: String, maxPx: Int): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSizeFor(maxOf(bounds.outWidth, bounds.outHeight), maxPx)
    }
    val decoded = BitmapFactory.decodeFile(absolutePath, options) ?: return null
    val longest = maxOf(decoded.width, decoded.height)
    val scaled = if (longest > maxPx) {
        val ratio = maxPx.toFloat() / longest
        Bitmap.createScaledBitmap(
            decoded,
            maxOf(1, (decoded.width * ratio).toInt()),
            maxOf(1, (decoded.height * ratio).toInt()),
            true,
        )
    } else {
        decoded
    }
    val opaque = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
    Canvas(opaque).apply {
        drawColor(Color.WHITE)
        drawBitmap(scaled, 0f, 0f, null)
    }
    if (scaled !== decoded) scaled.recycle()
    decoded.recycle()
    val output = ByteArrayOutputStream()
    val written = opaque.compress(Bitmap.CompressFormat.JPEG, THUMBNAIL_JPEG_QUALITY, output)
    opaque.recycle()
    return if (written) output.toByteArray() else null
}

private fun sampleSizeFor(longestSide: Int, maxPx: Int): Int {
    var sample = 1
    while (longestSide / (sample * 2) >= maxPx) sample *= 2
    return sample
}

private const val PNG_QUALITY = 100
