package com.vishruth.linq.net.server

import java.net.URLDecoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AttachmentHeaderTest {
    @Test
    fun asciiNamesAreKeptAndQuoted() {
        assertEquals(
            "attachment; filename=\"report 2024.pdf\"; filename*=UTF-8''report%202024.pdf",
            attachmentHeader("report 2024.pdf"),
        )
    }

    @Test
    fun quotesBackslashesAndNonAsciiAreReplacedInTheFallbackAndEncodedExactly() {
        val name = "M\u00FCnchen \"Q3\" \u65E5\u672C\\x;y%z.pdf"
        val header = attachmentHeader(name)
        assertTrue(header.all { it.code in 0x20..0x7E }, header)
        assertTrue(header.startsWith("attachment; filename=\"M_nchen _Q3_ ___x;y%z.pdf\"; "), header)
        val encoded = header.substringAfter("filename*=UTF-8''")
        assertTrue(encoded.none { it == '"' || it == ' ' || it == ';' || it == '\\' }, encoded)
        assertEquals(name, URLDecoder.decode(encoded.replace("+", "%2B"), Charsets.UTF_8))
        assertEquals("M%C3%BCnchen%20%22Q3%22%20%E6%97%A5%E6%9C%AC%5Cx%3By%25z.pdf", encoded)
    }

    @Test
    fun attrCharsAreNotEncoded() {
        assertEquals("a-b_c.d~e!f#g\$h&i+j^k`l|m", rfc5987Encode("a-b_c.d~e!f#g\$h&i+j^k`l|m"))
        assertEquals("%27%28%29%2A%2C", rfc5987Encode("'()*,"))
    }
}
