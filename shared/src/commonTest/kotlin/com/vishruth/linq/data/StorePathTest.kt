package com.vishruth.linq.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StorePathTest {

    @Test
    fun acceptsSimpleRelativePath() {
        assertEquals(listOf("abc-123", "file.txt"), StorePath.segmentsOrNull("abc-123/file.txt"))
    }

    @Test
    fun rejectsTraversalAndAbsolutePaths() {
        val bad = listOf(
            "", "/etc/passwd", "../x", "a/../x", "a/./b", "a//b", "a/", "..", "C:/x", "C:\\x",
            "a\\b", "a/b\u0000", "\\\\server\\share",
        )
        for (path in bad) assertNull(StorePath.segmentsOrNull(path), "should reject: $path")
    }

    @Test
    fun validatesIds() {
        assertTrue(StorePath.isValidId("0b7e5c9e-1a2b-4c3d-8e9f-0123456789ab"))
        assertFalse(StorePath.isValidId(""))
        assertFalse(StorePath.isValidId("../x"))
        assertFalse(StorePath.isValidId("a/b"))
        assertFalse(StorePath.isValidId("a".repeat(65)))
    }
}
