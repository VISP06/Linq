package com.vishruth.linq.ui

import com.vishruth.linq.ui.today.cards.FileKind
import com.vishruth.linq.ui.today.cards.fileKindOf
import kotlin.test.Test
import kotlin.test.assertEquals

class FileKindTest {
    @Test
    fun table() {
        val cases = listOf(
            fileKindOf("Report.PDF", null) to FileKind.PDF,
            fileKindOf("scan", "application/pdf") to FileKind.PDF,
            fileKindOf("IMG_1.heic", "image/heic") to FileKind.IMAGE,
            fileKindOf("logo.svg", null) to FileKind.IMAGE,
            fileKindOf("photo", "image/avif") to FileKind.IMAGE,
            fileKindOf("backup.zip", null) to FileKind.ARCHIVE,
            fileKindOf("logs.tar.gz", null) to FileKind.ARCHIVE,
            fileKindOf("bundle", "application/x-7z-compressed") to FileKind.ARCHIVE,
            fileKindOf("letter.docx", null) to FileKind.DOCUMENT,
            fileKindOf("readme.txt", null) to FileKind.DOCUMENT,
            fileKindOf("notes", "text/plain") to FileKind.DOCUMENT,
            fileKindOf("budget.xlsx", null) to FileKind.SHEET,
            fileKindOf("data.csv", null) to FileKind.SHEET,
            fileKindOf("x", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") to FileKind.SHEET,
            fileKindOf("deck.pptx", null) to FileKind.SLIDES,
            fileKindOf("x", "application/vnd.ms-powerpoint") to FileKind.SLIDES,
            fileKindOf("song.mp3", null) to FileKind.AUDIO,
            fileKindOf("memo", "audio/ogg") to FileKind.AUDIO,
            fileKindOf("clip.MP4", null) to FileKind.VIDEO,
            fileKindOf("clip", "video/webm") to FileKind.VIDEO,
            fileKindOf("Main.kt", null) to FileKind.CODE,
            fileKindOf("config.json", "application/json") to FileKind.CODE,
            fileKindOf("setup.exe", "application/x-msdownload") to FileKind.GENERIC,
            fileKindOf("noextension", null) to FileKind.GENERIC,
            fileKindOf(null, null) to FileKind.GENERIC,
            fileKindOf("data.bin", "application/octet-stream") to FileKind.GENERIC,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }
}
