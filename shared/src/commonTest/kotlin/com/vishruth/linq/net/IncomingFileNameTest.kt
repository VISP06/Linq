package com.vishruth.linq.net

import kotlin.test.Test
import kotlin.test.assertEquals

/** Items arriving from the other device always carry an extension when their type is known. */
class IncomingFileNameTest {
    private fun incoming(name: String, mime: String?, type: String = "IMAGE") =
        ItemDto("i", 1, "PHONE", type, fileName = name, mimeType = mime, sizeBytes = 10, syncSeq = 1).toItemOrNull()?.fileName

    @Test
    fun aMissingExtensionIsAddedFromTheMimeType() {
        assertEquals("Screenshot 2026-12-06 13-55-08.png", incoming("Screenshot 2026-12-06 13-55-08", "image/png"))
        assertEquals("Meeting 13.55.08.jpg", incoming("Meeting 13.55.08", "image/jpeg"))
        assertEquals("Version 1.2.pdf", incoming("Version 1.2", "application/pdf", type = "FILE"))
    }

    @Test
    fun anExistingExtensionIsKept() {
        assertEquals("photo.PNG", incoming("photo.PNG", "image/png"))
        assertEquals("backup.tar.gz", incoming("backup.tar.gz", "application/gzip", type = "FILE"))
        assertEquals("notes", incoming("notes", "application/octet-stream", type = "FILE"))
    }
}