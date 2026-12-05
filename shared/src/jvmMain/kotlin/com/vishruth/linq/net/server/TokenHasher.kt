package com.vishruth.linq.net.server

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object TokenHasher {
    private const val TOKEN_BYTES = 32

    /** A new 256-bit random token, Base64URL without padding. */
    fun newToken(random: SecureRandom): String {
        val bytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /** Lowercase hex SHA-256 of [token]. This is the only form in which a token is stored. */
    fun sha256Hex(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.encodeToByteArray()).joinToString("") { "%02x".format(it) }
}
