package com.vishruth.linq.platform.clipboard

import java.security.MessageDigest

/** SHA-256 of the UTF-8 text, as lowercase hex. Used to compare clipboard content without keeping it. */
internal fun sha256Of(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }
