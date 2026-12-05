package com.vishruth.linq.model

object LinkDetector {
    private val prefixes = listOf("http://", "https://")

    /** True when [text], after trimming, is a single http(s) URL with a host and no whitespace. */
    fun isLink(text: String): Boolean {
        val trimmed = text.trim()
        val prefix = prefixes.firstOrNull { trimmed.startsWith(it, ignoreCase = true) } ?: return false
        val rest = trimmed.substring(prefix.length)
        return rest.isNotEmpty() && rest.none { it.isWhitespace() || it.isISOControl() } && rest[0] != '/'
    }

    /** Picks [ItemType.LINK] for a single URL and [ItemType.TEXT] otherwise. */
    fun typeOf(text: String): ItemType = if (isLink(text)) ItemType.LINK else ItemType.TEXT
}
