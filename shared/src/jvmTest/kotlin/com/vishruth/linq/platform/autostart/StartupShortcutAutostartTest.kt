package com.vishruth.linq.platform.autostart

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.ui.Strings
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

/** Uses a temp folder as the "Startup folder" and a fake writer: the real Startup folder is never touched. */
class StartupShortcutAutostartTest {
    private lateinit var tempDir: File
    private lateinit var startupDir: File
    private lateinit var exe: File

    private class FakeWriter(var fails: Boolean = false) : ShortcutWriter {
        val written = mutableListOf<Triple<File, File, String>>()

        override fun write(link: File, target: File, arguments: String) {
            if (fails) throw IOException("denied")
            written += Triple(link, target, arguments)
            link.writeText("fake shortcut")
        }
    }

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("linq-autostart").toFile()
        startupDir = File(tempDir, "Startup")
        exe = File(tempDir, "Linq.exe").apply { writeText("exe") }
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun autostart(writer: ShortcutWriter, executable: File? = exe, dir: File? = startupDir) =
        StartupShortcutAutostart(dir, executable, writer, Dispatchers.Unconfined, ConsoleLogger)

    @Test
    fun enablingCreatesTheShortcutWithMinimizedAndDisablingRemovesIt() = runTest {
        val writer = FakeWriter()
        val autostart = autostart(writer)
        assertNull(autostart.unavailableReason)
        assertFalse(autostart.isEnabled())

        assertTrue(autostart.setEnabled(true))
        val link = File(startupDir, StartupShortcutAutostart.SHORTCUT_NAME)
        assertTrue(link.isFile)
        assertTrue(autostart.isEnabled())
        assertEquals(listOf(Triple(link, exe, "--minimized")), writer.written)

        assertTrue(autostart.setEnabled(false))
        assertFalse(link.exists())
        assertFalse(autostart.isEnabled())
        assertTrue(autostart.setEnabled(false))
    }

    @Test
    fun withoutAnInstalledExeTheSwitchIsUnavailableAndNothingIsWritten() = runTest {
        val writer = FakeWriter()
        val noExe = autostart(writer, executable = null)
        assertEquals(Strings.AUTOSTART_NOT_INSTALLED, noExe.unavailableReason)
        assertFalse(noExe.setEnabled(true))
        assertFalse(noExe.isEnabled())

        val deletedExe = autostart(writer, executable = File(tempDir, "gone.exe"))
        assertEquals(Strings.AUTOSTART_NOT_INSTALLED, deletedExe.unavailableReason)
        assertTrue(writer.written.isEmpty())
        assertFalse(startupDir.exists())
    }

    @Test
    fun withoutAStartupFolderTheSwitchIsUnavailable() = runTest {
        val autostart = autostart(FakeWriter(), dir = null)
        assertEquals(Strings.AUTOSTART_NO_FOLDER, autostart.unavailableReason)
        assertFalse(autostart.isEnabled())
        assertFalse(autostart.setEnabled(true))
    }

    @Test
    fun aFailingWriterReportsFailure() = runTest {
        val autostart = autostart(FakeWriter(fails = true))
        assertFalse(autostart.setEnabled(true))
        assertFalse(autostart.isEnabled())
    }

    @Test
    fun defaultPathsComeFromAppDataAndTheJpackageProperty() {
        assertEquals(
            File("C:\\Users\\u\\AppData\\Roaming", "Microsoft\\Windows\\Start Menu\\Programs\\Startup"),
            StartupShortcutAutostart.defaultStartupDir("C:\\Users\\u\\AppData\\Roaming"),
        )
        assertNull(StartupShortcutAutostart.defaultStartupDir(null))
        assertNull(StartupShortcutAutostart.defaultStartupDir(" "))
        assertEquals(File("C:\\Program Files\\Linq\\Linq.exe"), StartupShortcutAutostart.packagedExecutable("C:\\Program Files\\Linq\\Linq.exe"))
        assertNull(StartupShortcutAutostart.packagedExecutable(null))
    }
}
