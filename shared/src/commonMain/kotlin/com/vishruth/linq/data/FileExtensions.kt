package com.vishruth.linq.data

import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType

/** Extension rules for file names: what counts as an extension, which one a MIME type or file content has. */
object FileExtensions {
    private const val MAX_EXTENSION_LENGTH = 10
    private const val HEAD_BYTES = 16

    /** How many leading bytes [sniff] looks at. */
    const val SNIFF_BYTES = HEAD_BYTES

    private val byMime = mapOf(
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/bmp" to "bmp",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "application/x-zip-compressed" to "zip",
        "text/plain" to "txt",
    )

    /**
     * The extension of [name] in lower case, without the dot, or null when it has none. Only a real extension
     * counts: after the last dot, not at the start, 1 to 10 letters or digits with at least one letter. So
     * "a.PNG" is "png", "x.tar.gz" is "gz", but "Version 1.2", "13.55.08" and ".bashrc" have none.
     */
    fun of(name: String): String? {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return null
        val extension = name.substring(dot + 1)
        val valid = extension.length <= MAX_EXTENSION_LENGTH &&
            extension.all { it.isLetterOrDigit() && it.code < 128 } &&
            extension.any { it.isLetter() }
        return if (valid) extension.lowercase() else null
    }

    /** The usual extension for [mimeType] (parameters ignored), or null for unknown types. */
    fun forMime(mimeType: String?): String? =
        mimeType?.substringBefore(';')?.trim()?.lowercase()?.let { byMime[it] }

    /** The extension that the first bytes of a file reveal: PNG, JPEG, WebP, GIF, BMP or PDF; null otherwise. */
    fun sniff(head: ByteArray?): String? {
        if (head == null) return null
        ImageHeader.sniff(head)?.let { return it.extension }
        val pdf = "%PDF-".encodeToByteArray()
        return if (head.size >= pdf.size && pdf.indices.all { head[it] == pdf[it] }) "pdf" else null
    }

    /**
     * [chosen] (a name the user picked) with an extension: kept as it is when it already has a real one (also a
     * different one the user typed), else the extension of [suggested] is appended. Never appends twice.
     */
    fun withExtensionOf(chosen: String, suggested: String): String {
        if (of(chosen) != null) return chosen
        val extension = of(suggested) ?: return chosen
        return FileNameSanitizer.sanitize("${chosen.trimEnd('.', ' ')}.$extension")
    }
}

/**
 * The name to offer when saving [item]: its sanitized file name, with an extension added when it has none, taken
 * from the item's MIME type, else from [head] (the file's first bytes, see [FileExtensions.sniff]). An item without
 * a name is called "image" or "file".
 */
fun suggestedFileName(item: Item, head: ByteArray? = null): String {
    val fallback = if (item.type == ItemType.IMAGE) SUGGESTED_IMAGE_NAME else FileNameSanitizer.FALLBACK_NAME
    val name = FileNameSanitizer.sanitize(item.fileName?.takeIf { it.isNotBlank() } ?: fallback)
    if (FileExtensions.of(name) != null) return name
    val extension = FileExtensions.forMime(item.mimeType) ?: FileExtensions.sniff(head) ?: return name
    return FileNameSanitizer.sanitize("$name.$extension")
}

private const val SUGGESTED_IMAGE_NAME = "image"
