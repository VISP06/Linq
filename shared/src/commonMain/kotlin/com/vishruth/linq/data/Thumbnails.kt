package com.vishruth.linq.data

/**
 * Decodes the image at [absolutePath] with subsampling (never the full bitmap for large images) and returns
 * JPEG bytes (quality [THUMBNAIL_JPEG_QUALITY], white behind transparency) that fit in [maxPx] x [maxPx].
 * Returns null when the file is not a readable image.
 */
internal expect fun createThumbnail(absolutePath: String, maxPx: Int): ByteArray?

internal const val THUMBNAIL_JPEG_QUALITY = 85
