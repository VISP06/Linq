package com.vishruth.linq.platform

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class DesktopFileOpenerTest {
    private val root: File = Files.createTempDirectory("linq-open-test").toFile()
    private val openRoot = File(root, "Linq-open")
    private val files = FakeFileStore()
    private val opened = mutableListOf<File>()
    private var launchFails = false
    private val opener = DesktopFileOpener(
        fileStore = files,
        openRoot = openRoot,
        dispatcher = Dispatchers.Unconfined,
        logger = ConsoleLogger,
        launcher = { file ->
            if (launchFails) throw IOException("no association")
            opened += file
        },
        canLaunch = { true },
    )
    private val bytes = "%PDF-1.7 hello".encodeToByteArray()

    private fun file(name: String, id: String = "3f2c1d7e-0000-4000-8000-000000000001") = Item(
        id, 1, DeviceSource.PHONE, ItemType.FILE,
        fileName = name, localPath = "$id/stored-name.bin", fileStatus = FileStatus.READY,
    ).also { files.files["$id/stored-name.bin"] = bytes }

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun opensACopyNamedLikeTheOriginalInsideItsItemFolder() = runTest {
        val item = file("Quarterly report.pdf")
        assertEquals(OpenResult.Opened, opener.open(item))
        val copy = opened.single()
        assertEquals(File(File(openRoot, item.id), "Quarterly report.pdf"), copy)
        assertContentEquals(bytes, copy.readBytes())
        copy.writeText("edited by a viewer")
        assertContentEquals(bytes, files.files.getValue("${item.id}/stored-name.bin"), "the stored original is untouched")
    }

    @Test
    fun riskyTypesAreNeverOpened() = runTest {
        for (name in listOf("setup.exe", "invoice.pdf.exe", "run.bat", "app.apk", "x\u202Efdp.exe")) {
            assertEquals(OpenResult.Blocked, opener.open(file(name)), name)
        }
        assertTrue(opened.isEmpty())
        assertFalse(openRoot.exists(), "nothing was even copied")
    }

    @Test
    fun noAssociatedAppAndMissingBytesAreReported() = runTest {
        launchFails = true
        assertEquals(OpenResult.NoApp, opener.open(file("data.xyz")))
        launchFails = false
        assertEquals(OpenResult.Failed, opener.open(file("a.pdf").copy(localPath = "gone/x.pdf")))
        assertEquals(OpenResult.Failed, opener.open(file("a.pdf").copy(localPath = null)))
        val unsupported = DesktopFileOpener(files, openRoot, Dispatchers.Unconfined, ConsoleLogger, { opened += it }, canLaunch = { false })
        assertEquals(OpenResult.NoApp, unsupported.open(file("a.pdf")))
    }

    @Test
    fun theOpenFolderIsEmptiedOnStartAndStop() = runTest {
        File(openRoot, "old").mkdirs()
        File(openRoot, "old/left.pdf").writeText("x")
        opener.start()
        assertFalse(openRoot.exists())
        opener.open(file("a.pdf"))
        assertTrue(openRoot.exists())
        opener.stop()
        assertFalse(openRoot.exists())
    }
}
