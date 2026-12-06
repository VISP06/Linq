package com.vishruth.linq.platform.windows

import com.vishruth.linq.platform.SaveFilters
import com.vishruth.linq.platform.SaveRequest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/**
 * Checks the COM vtable slots and options against the real shell objects WITHOUT showing a dialog: the dialogs are
 * created and configured exactly as in the app, the settings are read back, and the objects are released. Show,
 * GetResult and GetResults need a user and are covered by the manual checks.
 */
class WindowsFileDialogsTest {
    private val dir: File = Files.createTempDirectory("linq-dialog").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun guidsUseTheWindowsMemoryLayout() {
        val bytes = guidBytes("C0B4E2F3-BA21-4773-8DBA-335EC946EB8B")
        val expected = intArrayOf(0xF3, 0xE2, 0xB4, 0xC0, 0x21, 0xBA, 0x73, 0x47, 0x8D, 0xBA, 0x33, 0x5E, 0xC9, 0x46, 0xEB, 0x8B)
        assertContentEquals(expected.map { it.toByte() }.toByteArray(), bytes)
    }

    @Test
    fun theSaveDialogIsConfiguredWithNameTypesFolderAndOverwritePrompt() {
        assumeTrue("Windows only", isWindows)
        val request = SaveRequest("Screenshot 2026-12-06 13-55-08.png", SaveFilters.forName("Screenshot 2026-12-06 13-55-08.png"))
        val read = WindowsFileDialogs.onStaThread {
            WindowsFileDialogs.createInstance(WindowsFileDialogs.CLSID_FILE_SAVE_DIALOG, WindowsFileDialogs.IID_FILE_SAVE_DIALOG).use { dialog ->
                WindowsFileDialogs.configureSave(dialog, "Save a copy", request, dir)
                listOf(
                    WindowsFileDialogs.fileName(dialog),
                    WindowsFileDialogs.fileTypeIndex(dialog),
                    WindowsFileDialogs.options(dialog),
                    WindowsFileDialogs.folder(dialog),
                )
            }
        }
        assertEquals("Screenshot 2026-12-06 13-55-08.png", read[0])
        assertEquals(1, read[1], "the file's own type is selected")
        val options = read[2] as Int
        assertTrue(options and WindowsFileDialogs.FOS_OVERWRITEPROMPT != 0, "asks before replacing a file")
        assertTrue(options and WindowsFileDialogs.FOS_FORCEFILESYSTEM != 0)
        assertEquals(dir.canonicalFile, (read[3] as File).canonicalFile, "opens in the default folder")
    }

    @Test
    fun theOpenDialogAllowsSeveralExistingFiles() {
        assumeTrue("Windows only", isWindows)
        val options = WindowsFileDialogs.onStaThread {
            WindowsFileDialogs.createInstance(WindowsFileDialogs.CLSID_FILE_OPEN_DIALOG, WindowsFileDialogs.IID_FILE_OPEN_DIALOG).use { dialog ->
                WindowsFileDialogs.configureOpen(dialog, "Add files to Linq")
                WindowsFileDialogs.options(dialog)
            }
        }
        assertTrue(options and WindowsFileDialogs.FOS_ALLOWMULTISELECT != 0)
        assertTrue(options and WindowsFileDialogs.FOS_FILEMUSTEXIST != 0)
    }

    @Test
    fun anUnknownComClassFailsWithAComException() {
        assumeTrue("Windows only", isWindows)
        val failure = runCatching {
            WindowsFileDialogs.onStaThread { WindowsFileDialogs.createInstance("00000000-0000-0000-0000-000000000001", WindowsFileDialogs.IID_FILE_SAVE_DIALOG) }
        }.exceptionOrNull()
        assertTrue(failure is ComException, "a failed CoCreateInstance becomes ComException, so the AWT fallback runs")
    }
}
