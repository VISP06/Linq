package com.vishruth.linq.platform

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class ZoneIdentifierTest {
    @Test
    fun contentMarksTheInternetZoneWithWindowsLineEnds() {
        assertEquals("[ZoneTransfer]\r\nZoneId=3\r\n", ZoneIdentifier.content())
        assertEquals("[ZoneTransfer]\r\nZoneId=2\r\n", ZoneIdentifier.content(zoneId = 2))
    }

    @Test
    fun markingNeverChangesTheFileItself() {
        val dir = Files.createTempDirectory("linq-zone").toFile()
        try {
            val file = File(dir, "saved.pdf").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            // True on NTFS, false elsewhere; either way the data stays the same (the stream itself is a manual check).
            ZoneIdentifier.mark(file)
            assertContentEquals(byteArrayOf(1, 2, 3), file.readBytes())
            assertEquals(3, file.length())
        } finally {
            dir.deleteRecursively()
        }
    }
}
