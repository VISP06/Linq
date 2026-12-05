package com.vishruth.linq.net.server

import java.security.SecureRandom
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TokenHasherTest {

    @Test
    fun hashesWithSha256AsLowercaseHex() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", TokenHasher.sha256Hex("abc"))
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", TokenHasher.sha256Hex(""))
    }

    @Test
    fun tokensAre256BitBase64UrlWithoutPaddingAndDiffer() {
        val random = SecureRandom()
        val first = TokenHasher.newToken(random)
        val second = TokenHasher.newToken(random)
        assertNotEquals(first, second)
        assertEquals(43, first.length)
        assertTrue(first.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertEquals(32, Base64.getUrlDecoder().decode(first).size)
    }
}
