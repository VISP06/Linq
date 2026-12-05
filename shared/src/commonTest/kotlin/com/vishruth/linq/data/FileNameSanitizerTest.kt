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

    @Test
    fun table() {
        val long = "x".repeat(300) + ".docx"
        val cases = listOf(
            "../../../etc/passwd" to "passwd",
            "..\\..\\boot.ini" to "boot.ini",
            ".." to "file",
            "..." to "file",
            "CON" to "_CON",
            "con.txt" to "_con.txt",
            "COM1.log" to "_COM1.log",
            "NUL .txt" to "_NUL .txt",
            "a<b>.txt" to "ab.txt",
            "report.pdf." to "report.pdf",
            "report.pdf  " to "report.pdf",
            "   " to "file",
            "M\u00FCnchen \u65E5\u672C.pdf" to "M\u00FCnchen \u65E5\u672C.pdf",
            "invoice\u202Efdp.exe" to "invoicefdp.exe",
            "zero\u200Bwidth.txt" to "zerowidth.txt",
            "tab\tname.txt" to "tabname.txt",
        )
        cases.forEach { (input, expected) -> assertEquals(expected, FileNameSanitizer.sanitize(input), input) }
        val cut = FileNameSanitizer.sanitize(long)
        assertEquals(200, cut.length)
        assertTrue(cut.endsWith(".docx"))
    }

    @Test
    fun longUnicodeNamesFitInTheByteLimitWithoutBrokenCharacters() {
        val emoji = "\uD83D\uDE00".repeat(150) + ".txt"
        val result = FileNameSanitizer.sanitize(emoji)
        assertTrue(result.encodeToByteArray().size <= FileNameSanitizer.MAX_NAME_BYTES, result)
        assertTrue(result.endsWith(".txt"))
        assertFalse(result.dropLast(4).last().isHighSurrogate())
        assertEquals(result, result.encodeToByteArray().decodeToString())
        val cjk = FileNameSanitizer.sanitize("\u6587".repeat(199) + ".pdf")
        assertTrue(cjk.encodeToByteArray().size <= FileNameSanitizer.MAX_NAME_BYTES)
        assertTrue(cjk.endsWith(".pdf"))
    }
}