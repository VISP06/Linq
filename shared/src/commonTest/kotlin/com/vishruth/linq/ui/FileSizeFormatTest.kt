package com.vishruth.linq.ui

import com.vishruth.linq.ui.format.formatFileSize
import kotlin.test.Test
import kotlin.test.assertEquals

class FileSizeFormatTest {

    @Test
    fun bytesHaveNoDecimal() {
        assertEquals("0 B", formatFileSize(0))
        assertEquals("1 B", formatFileSize(1))
        assertEquals("1023 B", formatFileSize(1023))
    }

    @Test
    fun negativeSizesClampToZero() {
        assertEquals("0 B", formatFileSize(-5))
    }

    @Test
    fun usesOneDecimalAndBinaryUnits() {
        assertEquals("1.0 KB", formatFileSize(1024))
        assertEquals("1.5 KB", formatFileSize(1536))
        assertEquals("1.4 MB", formatFileSize((1.4 * 1024 * 1024).toLong()))
        assertEquals("25.0 MB", formatFileSize(25L * 1024 * 1024))
        assertEquals("2.0 GB", formatFileSize(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun roundingUpCarriesIntoTheNextUnit() {
        assertEquals("1.0 MB", formatFileSize(1024L * 1024 - 1))
    }
}
