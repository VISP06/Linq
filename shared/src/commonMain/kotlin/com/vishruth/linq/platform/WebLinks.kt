package com.vishruth.linq.platform

/** True for plain http(s) links. Anything else (file:, javascript:, intent:) must never be opened. */
fun isWebLink(uri: String): Boolean =
    uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)
