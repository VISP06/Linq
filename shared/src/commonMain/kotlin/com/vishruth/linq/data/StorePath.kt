package com.vishruth.linq.data

import kotlinx.io.files.Path

/** Validates untrusted ids and relative paths before they are resolved against the store root. */
internal object StorePath {
    private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")

    fun isValidId(id: String): Boolean = idPattern.matches(id)

    /** Splits a relative `/`-separated path, or returns null when it could escape the root. */
    fun segmentsOrNull(relativePath: String): List<String>? {
        if (relativePath.isEmpty() || relativePath.startsWith("/")) return null
        val segments = relativePath.split('/')
        val valid = segments.all { segment ->
            segment.isNotEmpty() &&
                segment != "." &&
                segment != ".." &&
                segment.none { it == '\\' || it == ':' || it.isISOControl() }
        }
        return if (valid) segments else null
    }

    fun resolveOrNull(root: Path, relativePath: String): Path? {
        val segments = segmentsOrNull(relativePath) ?: return null
        return Path(root, *segments.toTypedArray())
    }
}
