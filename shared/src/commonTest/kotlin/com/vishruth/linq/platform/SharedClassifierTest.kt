package com.vishruth.linq.platform

import com.vishruth.linq.model.ItemType
import com.vishruth.linq.platform.share.classifyShared
import kotlin.test.Test
import kotlin.test.assertEquals

class SharedClassifierTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

    /** `ftypheic` box at offset 4: an HEIC photo. */
    private val heic = byteArrayOf(0, 0, 0, 0x18) + "ftypheic".encodeToByteArray() + ByteArray(8)
    private val pdf = "%PDF-1.7\n".encodeToByteArray()
    private val svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".encodeToByteArray()

    @Test
    fun table() {
        val image = ItemType.IMAGE
        val file = ItemType.FILE
        val cases = listOf(
            // Bytes known: they decide alone.
            classifyShared("image/png", "a.png", png) to image,
            classifyShared(null, null, jpeg) to image,
            classifyShared("application/octet-stream", "a.bin", png) to image,
            classifyShared("image/png", "photo.png", pdf) to file,
            classifyShared("image/heic", "IMG_0001.HEIC", heic) to file,
            classifyShared("image/png", "fake.png", heic) to file,
            classifyShared("image/svg+xml", "logo.svg", svg) to file,
            classifyShared("application/pdf", "doc.pdf", pdf) to file,
            classifyShared("image/png", "empty.png", ByteArray(0)) to file,
            // Only the MIME type.
            classifyShared("image/jpeg", null) to image,
            classifyShared("IMAGE/WEBP; q=1", null) to image,
            classifyShared("image/gif", "x") to image,
            classifyShared("image/bmp", "x") to image,
            classifyShared("image/heic", "x.heic") to file,
            classifyShared("image/heif", "x.heif") to file,
            classifyShared("image/avif", "x.avif") to file,
            classifyShared("image/tiff", "x.tif") to file,
            classifyShared("image/svg+xml", "x.svg") to file,
            classifyShared("image/x-adobe-dng", "x.dng") to file,
            classifyShared("application/pdf", "x.png") to file,
            // No useful MIME type: the extension.
            classifyShared(null, "shot.PNG") to image,
            classifyShared("application/octet-stream", "photo.jpeg") to image,
            classifyShared("", "photo.heic") to file,
            classifyShared(null, "raw.cr2") to file,
            classifyShared(null, "noextension") to file,
            classifyShared(null, null) to file,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }
}
