package com.vishruth.linq.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopDataTest {

    @Test
    fun usesAppDataWhenPresent() {
        assertEquals(File("C:\\Users\\me\\AppData\\Roaming", "Linq"), DesktopData.resolveDataDir("C:\\Users\\me\\AppData\\Roaming", "C:\\Users\\me"))
    }

    @Test
    fun fallsBackToUserHomeWhenAppDataMissingOrBlank() {
        assertEquals(File("C:\\Users\\me", ".linq"), DesktopData.resolveDataDir(null, "C:\\Users\\me"))
        assertEquals(File("C:\\Users\\me", ".linq"), DesktopData.resolveDataDir("  ", "C:\\Users\\me"))
    }
}
