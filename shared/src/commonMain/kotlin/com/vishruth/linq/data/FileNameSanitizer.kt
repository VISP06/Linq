package com.vishruth.linq.data

/** Turns untrusted file names into names that are safe on Windows and Android. */
object FileNameSanitizer {
    const val MAX_NAME_LENGTH = 128
    const val FALLBACK_NAME = "file"

    private const val MAX_EXTENSION_LENGTH = 16
    private val forbiddenChars = setOf('<', '>', ':', '"', '|', '?', '*', '/', '\\')
    private val reservedNames = buildSet {
        addAll(listOf("CON", "PRN", "AUX", "NUL"))
        for (i in 1..9) {
            add("COM$i")
            add("LPT$i")
        }
    }
    private val extensionsByMime = mapOf(
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "application/pdf" to "pdf",
    )

    /**
     * Returns a safe file name. Path parts are dropped, control and reserved characters removed,
     * reserved device names prefixed with `_` and the length limited. A missing extension is added
     * from [mimeType] when it is a well-known type.
     */
    fun sanitize(name: String, mimeType: String? = null): String {
        val lastSegment = name.substringAfterLast('/').substringAfterLast('\\')
        var cleaned = lastSegment
            .filterNot { it.isISOControl() || it in forbiddenChars }
            .replace(Regex("\\.{2,}"), ".")
            .trim()
            .trimEnd('.', ' ')
            .trimStart('.')
        if (cleaned.isEmpty()) cleaned = FALLBACK_NAME
        cleaned = withMimeExtension(cleaned, mimeType)
        if (cleaned.substringBefore('.').uppercase() in reservedNames) cleaned = "_$cleaned"
        return limitLength(cleaned)
    }

    private fun withMimeExtension(name: String, mimeType: String?): String {
        if (name.contains('.')) return name
        val extension = mimeType?.substringBefore(';')?.trim()?.lowercase()?.let { extensionsByMime[it] }
        return if (extension == null) name else "$name.$extension"
    }

    private fun limitLength(name: String): String {
        if (name.length <= MAX_NAME_LENGTH) return name
        val dot = name.lastIndexOf('.')
        val extension = if (dot > 0 && name.length - dot <= MAX_EXTENSION_LENGTH) name.substring(dot) else ""
        return name.take(MAX_NAME_LENGTH - extension.length) + extension
    }
}
