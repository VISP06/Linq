package com.vishruth.linq.core

/** SHA-256 of [data]. */
expect fun sha256(data: ByteArray): ByteArray

/** HMAC-SHA256 of [message] with [key]. */
expect fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray

/** [size] bytes from the platform's cryptographically strong random generator. */
expect fun secureRandomBytes(size: Int): ByteArray

/** Compares two byte arrays in time that depends only on their lengths, not on where they differ. */
fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != b.size) return false
    var diff = 0
    for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
    return diff == 0
}