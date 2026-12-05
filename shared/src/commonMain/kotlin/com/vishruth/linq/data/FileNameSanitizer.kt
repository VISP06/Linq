package com.vishruth.linq.data

/** Turns untrusted file names into names that are safe on Windows and Android. */
object FileNameSanitizer {
    const val MAX_NAME_LENGTH = 200

    /** Android file systems (ext4, f2fs) allow 255 bytes per name; this leaves room for " (12)" and temp suffixes. */
    const val MAX_NAME_BYTES = 240
    const val FALLBACK_NAME = "file"

    private const val MAX_EXTENSION_LENGTH = 16
    private val forbiddenChars = setOf('<', '>', ':', '"', '|', '?', '*', '/', '\\')

    /** Invisible direction and zero-width marks: they can disguise an extension ("invoice\u202Efdp.exe"). */
    private val invisibleChars = buildSet {
        addAll('\u200B'..'\u200F')
        addAll('\u202A'..'\u202E')
        addAll('\u2066'..'\u2069')
        add('\u061C')
        add('\uFEFF')
    }
    private val reservedNames = buildSet {
        addAll(listOf("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$"))
        for (i in 0..9) {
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
     * Returns a safe file name. Path parts are dropped, control, invisible and reserved characters removed,
     * trailing dots and spaces trimmed, reserved device names prefixed with `_` and the length limited to
     * [MAX_NAME_LENGTH] characters and [MAX_NAME_BYTES] UTF-8 bytes, keeping the extension. A missing extension is
     * added from [mimeType] when it is a well-known type. An empty result becomes [FALLBACK_NAME].
     */
    fun sanitize(name: String, mimeType: String? = null): String {
        val lastSegment = name.substringAfterLast('/').substringAfterLast('\\')
        var cleaned = lastSegment
            .filterNot { it.isISOControl() || it in forbiddenChars || it in invisibleChars }
            .replace(Regex("\\.{2,}"), ".")
            .trim()
            .trimEnd('.', ' ')
            .trimStart('.')
        if (cleaned.isEmpty()) cleaned = FALLBACK_NAME
        cleaned = withMimeExtension(cleaned, mimeType)
        if (cleaned.substringBefore('.').trimEnd().uppercase() in reservedNames) cleaned = "_$cleaned"
        return limitLength(cleaned)
    }

    private fun withMimeExtension(name: String, mimeType: String?): String {
        if (name.contains('.')) return name
        val extension = mimeType?.substringBefore(';')?.trim()?.lowercase()?.let { extensionsByMime[it] }
        return if (extension == null) name else "$name.$extension"
    }

    private fun limitLength(name: String): String {
        if (name.length <= MAX_NAME_LENGTH && utf8Size(name) <= MAX_NAME_BYTES) return name
        val dot = name.lastIndexOf('.')
        val extension = if (dot > 0 && name.length - dot <= MAX_EXTENSION_LENGTH) name.substring(dot) else ""
        var base = name.substring(0, name.length - extension.length)
        base = cutAt(base, MAX_NAME_LENGTH - extension.length)
        while (base.isNotEmpty() && utf8Size(base) + utf8Size(extension) > MAX_NAME_BYTES) base = cutAt(base, base.length - 1)
        return base.trimEnd('.', ' ').ifEmpty { FALLBACK_NAME } + extension
    }

    /** The first [length] characters, never splitting a surrogate pair. */
    private fun cutAt(text: String, length: Int): String {
        if (length >= text.length) return text
        val end = if (length > 0 && text[length - 1].isHighSurrogate()) length - 1 else length
        return text.substring(0, end.coerceAtLeast(0))
    }

    private fun utf8Size(text: String): Int = text.encodeToByteArray().size
}
