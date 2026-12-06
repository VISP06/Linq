package com.vishruth.linq.data

import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.platform.SaveFilters
import kotlin.test.Test
import kotlin.test.assertEquals

class FileExtensionsTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    private val gif = "GIF89a".encodeToByteArray()
    private val webp = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".encodeToByteArray()
    private val bmp = ByteArray(30).also { it[0] = 'B'.code.toByte(); it[1] = 'M'.code.toByte() }
    private val pdf = "%PDF-1.7\n".encodeToByteArray()

    private fun item(name: String?, mime: String?, type: ItemType = ItemType.IMAGE) =
        Item(id = "i", createdAt = 1, source = DeviceSource.LAPTOP, type = type, fileName = name, mimeType = mime)

    @Test
    fun suggestedNameTable() {
        data class Case(val name: String?, val mime: String?, val head: ByteArray?, val type: ItemType, val expected: String)
        val cases = listOf(
            Case("Screenshot 2026-12-06 13-55-08", "image/png", null, ItemType.IMAGE, "Screenshot 2026-12-06 13-55-08.png"),
            Case("Screenshot 2026-12-06 13-55-08", null, png, ItemType.IMAGE, "Screenshot 2026-12-06 13-55-08.png"),
            Case("Screenshot 2026-12-06 13-55-08", "application/octet-stream", png, ItemType.IMAGE, "Screenshot 2026-12-06 13-55-08.png"),
            Case("Screenshot 2026-12-06 13-55-08.png", "image/png", png, ItemType.IMAGE, "Screenshot 2026-12-06 13-55-08.png"),
            Case("Photo.PNG", "image/png", null, ItemType.IMAGE, "Photo.PNG"),
            Case("backup.tar.gz", "application/gzip", null, ItemType.FILE, "backup.tar.gz"),
            Case("Version 1.2", "application/pdf", null, ItemType.FILE, "Version 1.2.pdf"),
            Case("Meeting 13.55.08", null, jpeg, ItemType.IMAGE, "Meeting 13.55.08.jpg"),
            Case("IMG_0001", "image/heic", null, ItemType.FILE, "IMG_0001.heic"),
            Case("IMG_0002.HEIC", "image/heic", null, ItemType.FILE, "IMG_0002.HEIC"),
            Case("holiday", "image/jpeg", null, ItemType.IMAGE, "holiday.jpg"),
            Case("anim", null, gif, ItemType.IMAGE, "anim.gif"),
            Case("sticker", null, webp, ItemType.IMAGE, "sticker.webp"),
            Case("scan", null, bmp, ItemType.IMAGE, "scan.bmp"),
            Case("report", null, pdf, ItemType.FILE, "report.pdf"),
            Case("notes", "application/octet-stream", "hello".encodeToByteArray(), ItemType.FILE, "notes"),
            Case("", "image/png", null, ItemType.IMAGE, "image.png"),
            Case(null, null, null, ItemType.FILE, "file"),
            Case("   ", "application/pdf", null, ItemType.FILE, "file.pdf"),
        )
        for (case in cases) {
            assertEquals(case.expected, suggestedFileName(item(case.name, case.mime, case.type), case.head), "name=${case.name} mime=${case.mime}")
        }
    }

    @Test
    fun onlyRealExtensionsCount() {
        val expected = mapOf(
            "a.png" to "png", "A.PNG" to "png", "x.tar.gz" to "gz", "Report.final" to "final", "song.mp3" to "mp3",
            "Version 1.2" to null, "13.55.08" to null, ".bashrc" to null, "name." to null, "no extension" to null,
            "weird.ex t" to null, "long.abcdefghijk" to null, "umlaut.päng" to null,
        )
        for ((name, extension) in expected) assertEquals(extension, FileExtensions.of(name), name)
    }

    @Test
    fun theChosenNameKeepsOrGetsAnExtension() {
        val suggested = "Screenshot 2026-12-06 13-55-08.png"
        assertEquals("Screenshot 2026-12-06 13-55-08.png", FileExtensions.withExtensionOf("Screenshot 2026-12-06 13-55-08", suggested))
        assertEquals("Screenshot 2026-12-06 13-55-08.png", FileExtensions.withExtensionOf("Screenshot 2026-12-06 13-55-08.png", suggested))
        assertEquals("shot.PNG", FileExtensions.withExtensionOf("shot.PNG", suggested), "no double append for upper case")
        assertEquals("shot.jpg", FileExtensions.withExtensionOf("shot.jpg", suggested), "a different valid extension is respected")
        assertEquals("my 1.2.png", FileExtensions.withExtensionOf("my 1.2", suggested))
        assertEquals("shot.png", FileExtensions.withExtensionOf("shot.", suggested))
        assertEquals("notes", FileExtensions.withExtensionOf("notes", "notes"), "nothing to append")
    }

    @Test
    fun dialogFiltersPutTheOwnTypeFirst() {
        assertEquals(listOf("PNG image (*.png)", "All files (*.*)"), SaveFilters.forName("a.png").map { it.label })
        assertEquals("*.jpg;*.jpeg", SaveFilters.forName("a.JPEG").first().spec)
        assertEquals("JPEG image (*.jpg;*.jpeg)", SaveFilters.forName("a.jpg").first().label)
        assertEquals("PDF document (*.pdf)", SaveFilters.forName("a.pdf").first().label)
        assertEquals(listOf("ZIP file (*.zip)", "All files (*.*)"), SaveFilters.forName("Archive.zip").map { it.label })
        assertEquals(listOf("*.*"), SaveFilters.forName("notes").single().patterns)
    }

    @Test
    fun sanitizerAddsTheMimeExtensionWhenADotIsNotAnExtension() {
        assertEquals("Version 1.2.pdf", FileNameSanitizer.sanitize("Version 1.2", "application/pdf"))
        assertEquals("a.b", FileNameSanitizer.sanitize("a.b", "application/pdf"), "a real (if odd) extension is kept")
        assertEquals("shot.png", FileNameSanitizer.sanitize("shot", "image/png"))
    }
}
