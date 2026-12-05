package com.vishruth.linq.model

import kotlin.test.Test
import kotlin.test.assertEquals

class RiskyFilesTest {
    @Test
    fun table() {
        val risky = listOf(
            "setup.exe", "SETUP.EXE", "x.msi", "run.bat", "run.cmd", "a.com", "s.scr", "p.pif", "script.ps1", "mod.psm1",
            "v.vbs", "v.vbe", "code.js", "code.jse", "w.wsf", "w.wsh", "page.hta", "app.jar", "link.lnk", "keys.reg",
            "lib.dll", "panel.cpl", "snap.msc", "patch.msp", "pkg.appx", "pkg.msix", "app.apk", "app.xapk",
            "invoice.pdf.exe", "photo.jpg.scr", "C:\\Downloads\\run.bat", "dir/run.bat",
            "invoice\u202Efdp.exe", "harmless\u202E.txt",
            "photo .exe", "report .pdf", "run.bat.", "run.bat ", "file.exe ",
        )
        val safe = listOf(
            "report.pdf", "photo.jpg", "notes.txt", "archive.zip", "exe", "readme", "my.exe.pdf", "data.json",
            "page.html", "sheet.xlsx", "song.mp3", "x.ps", "command.md", "jar", ".js.txt",
        )
        risky.forEach { assertEquals(true, isRiskyForOpen(it), it) }
        safe.forEach { assertEquals(false, isRiskyForOpen(it), it) }
    }
}
