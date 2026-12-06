package com.vishruth.linq.platform

import com.vishruth.linq.data.FileNameSanitizer
import com.vishruth.linq.data.ImageFormat
import com.vishruth.linq.data.MimeTypes

/** The name and MIME type a saved copy gets. */
data class SaveTarget(val displayName: String, val mimeType: String)

/** Pure naming rules for saving a stored file outside the app (no MediaStore, no file system). */
object SaveNames {
    const val DEFAULT_IMAGE_NAME = "image"
    const val DEFAULT_IMAGE_MIME = "image/png"
    private const val UNIQUE_ATTEMPTS = 1_000

    private val extensionAliases = mapOf("jpg" to setOf("jpg", "jpeg"))

    /**
     * The saved name keeps the item's MIME type, and its extension matches it: a missing or different extension
     * gets the right one appended. An unknown or missing MIME type is guessed from the extension, else PNG.
     */
    fun forImage(fileName: String?, mimeType: String?): SaveTarget {
        val name = FileNameSanitizer.sanitize(fileName?.takeIf { it.isNotBlank() } ?: DEFAULT_IMAGE_NAME)
        val format = formatOf(mimeType) ?: formatOf(extensionOf(name)) ?: formatOf(DEFAULT_IMAGE_MIME)
        val expected = requireNotNull(format) { "PNG is a known format" }
        val allowed = extensionAliases[expected.extension] ?: setOf(expected.extension)
        val extension = extensionOf(name)
        val finalName = if (extension != null && extension in allowed) name else FileNameSanitizer.sanitize("$name.${expected.extension}")
        return SaveTarget(finalName, expected.mimeType)
    }

    /**
     * A FILE keeps its (sanitized) name and its normalized MIME type, "file" when it has no name. A name without an
     * extension gets the one of a well-known MIME type ("report" + application/pdf -> "report.pdf").
     */
    fun forFile(fileName: String?, mimeType: String?): SaveTarget =
        SaveTarget(
            FileNameSanitizer.sanitize(fileName?.takeIf { it.isNotBlank() } ?: FileNameSanitizer.FALLBACK_NAME, mimeType),
            MimeTypes.normalize(mimeType),
        )

    /** [name], or `name (1).ext`, `name (2).ext`... the first one for which [exists] is false. */
    fun uniqueName(name: String, exists: (String) -> Boolean): String {
        if (!exists(name)) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        for (n in 1..UNIQUE_ATTEMPTS) {
            val candidate = FileNameSanitizer.sanitize("$base ($n)$extension")
            if (!exists(candidate)) return candidate
        }
        return FileNameSanitizer.sanitize("$base (${UNIQUE_ATTEMPTS + 1})$extension")
    }

    /**
     * The shared storage root for an app-specific external directory such as
     * `/storage/emulated/0/Android/data/<package>/files/Pictures`: the folder above `Android/data`. Null when the
     * path does not have that shape. Used on Android 7 to 9 only, where Linq writes to `Pictures/Linq` directly.
     */
    fun sharedStorageRoot(appExternalDir: String): String? {
        val parts = appExternalDir.replace('\\', '/').trimEnd('/').split('/')
        val index = parts.indices.lastOrNull { it + 1 < parts.size && parts[it] == "Android" && parts[it + 1] == "data" }
            ?: return null
        if (index == 0) return null
        return parts.take(index).joinToString("/").ifEmpty { null }
    }

    private fun extensionOf(name: String): String? =
        name.substringAfterLast('.', missingDelimiterValue = "").lowercase().takeIf { it.isNotEmpty() }

    private fun formatOf(value: String?): ImageFormat? {
        val key = value?.substringBefore(';')?.trim()?.lowercase() ?: return null
        return ImageFormat.entries.firstOrNull { it.mimeType == key || it.extension == key || (key == "jpeg" && it == ImageFormat.JPEG) }
    }
}
