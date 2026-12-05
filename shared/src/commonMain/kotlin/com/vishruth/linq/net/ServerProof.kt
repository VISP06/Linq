package com.vishruth.linq.net

import com.vishruth.linq.core.hmacSha256
import com.vishruth.linq.core.sha256
import kotlin.io.encoding.Base64

/**
 * The `/verify` challenge, shared by the laptop and the phone. Both sides know the token hash (the laptop stores
 * only that, the phone hashes its token), so a laptop that answers with HMAC-SHA256(key = SHA-256(token) bytes,
 * message = nonce) proves it is the paired laptop without the token ever being sent.
 */
object ServerProof {
    const val MIN_NONCE_BYTES = 16
    const val MAX_NONCE_BYTES = 32

    private val base64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

    /** The SHA-256 of a token: the same bytes the laptop stores (as hex). */
    fun tokenHash(token: String): ByteArray = sha256(token.encodeToByteArray())

    fun proof(tokenHash: ByteArray, nonce: ByteArray): ByteArray = hmacSha256(tokenHash, nonce)

    fun encode(bytes: ByteArray): String = base64Url.encode(bytes)

    /** Base64URL without padding; null when [text] is not valid. Padding is tolerated. */
    fun decode(text: String): ByteArray? = try {
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Lowercase hex (the stored token hash format) to bytes, or null when malformed. */
    fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return ByteArray(hex.length / 2) { i ->
            val high = hex[2 * i].digitToIntOrNull(16) ?: return null
            val low = hex[2 * i + 1].digitToIntOrNull(16) ?: return null
            ((high shl 4) or low).toByte()
        }
    }
}
