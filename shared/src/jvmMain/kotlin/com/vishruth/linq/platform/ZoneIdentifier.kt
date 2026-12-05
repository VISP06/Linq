package com.vishruth.linq.platform

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * The "Mark of the Web": an NTFS alternate data stream `<file>:Zone.Identifier` that makes Windows treat a saved
 * file as downloaded from the internet (SmartScreen, Office Protected View, the "Unblock" box in Properties).
 */
object ZoneIdentifier {
    const val INTERNET_ZONE = 3
    private const val STREAM_SUFFIX = ":Zone.Identifier"

    /** The stream content for [zoneId]. */
    fun content(zoneId: Int = INTERNET_ZONE): String = "[ZoneTransfer]\r\nZoneId=$zoneId\r\n"

    /**
     * Best effort: writes the stream next to [file]. Returns false when it cannot (FAT32/exFAT volumes, network
     * shares without streams, other operating systems); the saved file itself is never affected.
     */
    fun mark(file: File): Boolean = try {
        // java.nio rejects ':' in a path; java.io passes it to Windows, which opens the stream.
        FileOutputStream(file.absolutePath + STREAM_SUFFIX).use { it.write(content().toByteArray(Charsets.US_ASCII)) }
        true
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
