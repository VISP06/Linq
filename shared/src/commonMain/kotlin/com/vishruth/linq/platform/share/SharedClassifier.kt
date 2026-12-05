package com.vishruth.linq.platform.share

import com.vishruth.linq.data.ImageFormat
import com.vishruth.linq.data.ImageHeader
import com.vishruth.linq.model.ItemType

/**
 * Decides whether shared or imported content becomes an IMAGE (Linq can preview it: PNG, JPEG, WebP, GIF, BMP)
 * or a FILE (everything else, including HEIC, HEIF, AVIF, TIFF, SVG and camera RAW).
 *
 * When the first bytes are known ([head]), they decide alone: a "photo.png" that is not really a PNG is a FILE.
 * Without bytes, the MIME type decides, else the extension of [fileName].
 */
fun classifyShared(mimeType: String?, fileName: String?, head: ByteArray? = null): ItemType {
    if (head != null) return if (ImageHeader.sniff(head) != null) ItemType.IMAGE else ItemType.FILE
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase()
    if (!mime.isNullOrEmpty() && mime != "application/octet-stream") {
        return if (ImageFormat.entries.any { it.mimeType == mime }) ItemType.IMAGE else ItemType.FILE
    }
    val extension = fileName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase().orEmpty()
    return if (extension in previewableExtensions) ItemType.IMAGE else ItemType.FILE
}

private val previewableExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
