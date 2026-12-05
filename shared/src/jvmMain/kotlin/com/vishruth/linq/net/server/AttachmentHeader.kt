package com.vishruth.linq.net.server

/**
 * `Content-Disposition: attachment` for [fileName] (RFC 6266): an ASCII `filename` fallback (non-ASCII, quotes,
 * backslashes and controls become `_`) plus `filename*=UTF-8''...` with the exact name percent-encoded (RFC 5987).
 */
internal fun attachmentHeader(fileName: String): String {
    val fallback = fileName.map { if (it.code in 0x20..0x7E && it != '"' && it != '\\') it else '_' }.joinToString("")
    return "attachment; filename=\"$fallback\"; filename*=UTF-8''${rfc5987Encode(fileName)}"
}

/** Percent-encodes every UTF-8 byte that is not an RFC 5987 `attr-char`. */
internal fun rfc5987Encode(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val char = code.toChar()
        if (code < 0x80 && (char.isLetterOrDigit() || char in ATTR_PUNCTUATION)) {
            append(char)
        } else {
            append('%')
            append(HEX[code shr 4])
            append(HEX[code and 0x0F])
        }
    }
}

private const val ATTR_PUNCTUATION = "!#$&+-.^_`|~"
private const val HEX = "0123456789ABCDEF"
