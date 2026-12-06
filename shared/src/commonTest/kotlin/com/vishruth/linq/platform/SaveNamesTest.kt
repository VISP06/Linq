package com.vishruth.linq.platform

import com.vishruth.linq.data.FileNameSanitizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SaveNamesTest {
    @Test
    fun imageNamesKeepTheMimeTypeAndAMatchingExtension() {
        val cases = listOf(
            SaveNames.forImage("Screenshot 2025-01-02 10-00-00.png", "image/png") to
                SaveTarget("Screenshot 2025-01-02 10-00-00.png", "image/png"),
            SaveNames.forImage("photo.jpeg", "image/jpeg") to SaveTarget("photo.jpeg", "image/jpeg"),
            SaveNames.forImage("photo.JPG", "image/jpeg") to SaveTarget("photo.JPG", "image/jpeg"),
            SaveNames.forImage("photo", "image/webp") to SaveTarget("photo.webp", "image/webp"),
            SaveNames.forImage("photo.png", "image/jpeg") to SaveTarget("photo.png.jpg", "image/jpeg"),
            SaveNames.forImage("anim.gif", null) to SaveTarget("anim.gif", "image/gif"),
            SaveNames.forImage("scan.bmp", "application/octet-stream") to SaveTarget("scan.bmp", "image/bmp"),
            SaveNames.forImage(null, null) to SaveTarget("image.png", "image/png"),
            SaveNames.forImage("  ", "image/jpeg") to SaveTarget("image.jpg", "image/jpeg"),
            SaveNames.forImage("../../etc/CON", "image/png") to SaveTarget("_CON.png", "image/png"),
            SaveNames.forImage("a.png", "IMAGE/PNG; charset=binary") to SaveTarget("a.png", "image/png"),
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun longNamesStayWithinTheLimitAndKeepTheExtension() {
        val target = SaveNames.forImage("x".repeat(300), "image/png")
        assertEquals(FileNameSanitizer.MAX_NAME_LENGTH, target.displayName.length)
        assertEquals(true, target.displayName.endsWith(".png"))
    }

    @Test
    fun uniqueNamesCountUp() {
        val taken = setOf("a.png", "a (1).png", "noext")
        assertEquals("b.png", SaveNames.uniqueName("b.png", taken::contains))
        assertEquals("a (2).png", SaveNames.uniqueName("a.png", taken::contains))
        assertEquals("noext (1)", SaveNames.uniqueName("noext", taken::contains))
    }

    @Test
    fun sharedStorageRootIsTheFolderAboveAndroidData() {
        assertEquals(
            "/storage/emulated/0",
            SaveNames.sharedStorageRoot("/storage/emulated/0/Android/data/com.vishruth.linq/files/Pictures"),
        )
        assertEquals("/sdcard", SaveNames.sharedStorageRoot("/sdcard/Android/data/com.vishruth.linq/files/"))
        assertNull(SaveNames.sharedStorageRoot("/data/user/0/com.vishruth.linq/files"))
        assertNull(SaveNames.sharedStorageRoot("Android/data/x"))
    }

    @Test
    fun fileNamesKeepTheirNameAndANormalizedType() {
        assertEquals(SaveTarget("Report.pdf", "application/pdf"), SaveNames.forFile("Report.pdf", "Application/PDF"))
        assertEquals(SaveTarget("notes", "application/octet-stream"), SaveNames.forFile("notes", null))
        assertEquals(SaveTarget("file.txt", "text/plain"), SaveNames.forFile(" ", "text/plain; charset=utf-8"))
        assertEquals(SaveTarget("report.pdf", "application/pdf"), SaveNames.forFile("report", "application/pdf"))
        assertEquals(SaveTarget("IMG_0001.heic", "image/heic"), SaveNames.forFile("IMG_0001", "image/heic"))
        assertEquals(SaveTarget("Version 1.2.zip", "application/zip"), SaveNames.forFile("Version 1.2", "application/zip"))
        assertEquals(SaveTarget("x.pdf.exe", "application/octet-stream"), SaveNames.forFile("..\\x.pdf.exe", "bogus"))
    }
}