package com.vishruth.linq.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileNameSanitizerTest {

    @Test
    fun keepsNormalNames() {
        assertEquals("report 2024.pdf", FileNameSanitizer.sanitize("report 2024.pdf"))
    }

    @Test
    fun dropsPathPartsAndTraversal() {
        assertEquals("passwd", FileNameSanitizer.sanitize("../../etc/passwd"))
        assertEquals("evil.txt", FileNameSanitizer.sanitize("C:\\Windows\\..\\evil.txt"))
        assertEquals(FileNameSanitizer.FALLBACK_NAME, FileNameSanitizer.sanitize(".."))
        assertEquals(FileNameSanitizer.FALLBACK_NAME, FileNameSanitizer.sanitize("a/"))
    }

    @Test
    fun removesControlAndForbiddenCharacters() {
        assertEquals("ab.txt", FileNameSanitizer.sanitize("a\u0000b\u0007<>:\"|?*.txt"))
    }

    @Test
    fun prefixesReservedWindowsNames() {
        for (name in listOf("CON", "nul", "PRN.txt", "aux.tar.gz", "COM1", "lpt9.log")) {
            val result = FileNameSanitizer.sanitize(name)
            assertTrue(result.startsWith("_"), "$name -> $result")
        }
        assertEquals("CONSOLE.txt", FileNameSanitizer.sanitize("CONSOLE.txt"))
    }

    @Test
    fun trimsTrailingDotsAndSpaces() {
        assertEquals("name", FileNameSanitizer.sanitize("name. . "))
    }

    @Test
    fun limitsLengthAndKeepsExtension() {
        val result = FileNameSanitizer.sanitize("a".repeat(500) + ".pdf")
        assertEquals(FileNameSanitizer.MAX_NAME_LENGTH, result.length)
        assertTrue(result.endsWith(".pdf"))
    }

    @Test
    fun addsExtensionFromKnownMimeType() {
        assertEquals("screenshot.png", FileNameSanitizer.sanitize("screenshot", "image/png"))
        assertEquals("screenshot", FileNameSanitizer.sanitize("screenshot", "application/x-unknown"))
        assertFalse(FileNameSanitizer.sanitize("photo.jpg", "image/png").endsWith(".png"))
    }
}
