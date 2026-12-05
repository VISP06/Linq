package com.vishruth.linq.platform

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class DesktopFileSaverTest {
    private val dir: File = Files.createTempDirectory("linq-save").toFile()
    private val files = FakeFileStore()
    private val suggested = mutableListOf<String>()
    private var choice: File? = null
    private val picker = SaveLocationPicker { name ->
        suggested += name
        choice
    }
    private var freeBytes: Long? = null
    private val marked = mutableListOf<File>()
    private val saver = DesktopFileSaver(
        files, picker, Dispatchers.Unconfined, ConsoleLogger,
        freeSpace = { freeBytes },
        markDownloaded = { marked += it; true },
    )
    private val bytes = Random(7).nextBytes(300_000)
    private val item = Item(
        "i", 1, DeviceSource.PHONE, ItemType.IMAGE,
        fileName = "Screenshot 2025-01-02 10-00-00.png", localPath = "i/i.png", fileStatus = FileStatus.READY,
    )

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun savesAByteIdenticalCopyWhereTheUserChose() = runTest {
        files.files["i/i.png"] = bytes
        choice = File(dir, "copy.png")
        val result = saver.save(item)
        assertEquals(SaveResult.Saved(dir.absolutePath, "copy.png"), result)
        assertEquals(listOf(File(dir, "copy.png").absoluteFile), marked, "the copy is marked as downloaded")
        assertEquals(listOf("Screenshot 2025-01-02 10-00-00.png"), suggested)
        assertContentEquals(bytes, File(dir, "copy.png").readBytes())
        assertEquals(listOf("copy.png"), dir.list()?.toList(), "no temp file is left")
    }

    @Test
    fun overwritesAnExistingFileTheDialogConfirmed() = runTest {
        files.files["i/i.png"] = bytes
        File(dir, "copy.png").writeText("old")
        choice = File(dir, "copy.png")
        saver.save(item)
        assertContentEquals(bytes, File(dir, "copy.png").readBytes())
    }

    @Test
    fun cancelMissingFileAndUnwritableTargetsAreReported() = runTest {
        choice = null
        files.files["i/i.png"] = bytes
        assertEquals(SaveResult.Cancelled, saver.save(item))
        choice = File(dir, "copy.png")
        assertEquals(SaveResult.Failed, saver.save(item.copy(localPath = "gone/x.png")))
        assertEquals(SaveResult.Failed, saver.save(item.copy(localPath = null)))
        choice = File(File(dir, "no-such-folder"), "copy.png")
        assertEquals(SaveResult.Failed, saver.save(item))
        assertTrue(dir.list()?.isEmpty() == true)
    }

    @Test
    fun aFullTargetDiskIsReportedBeforeWriting() = runTest {
        files.files["i/i.png"] = bytes
        choice = File(dir, "copy.png")
        freeBytes = 50L * 1024 * 1024
        assertEquals(SaveResult.NoSpace, saver.save(item.copy(sizeBytes = bytes.size.toLong())))
        assertTrue(dir.list()?.isEmpty() == true)
        freeBytes = 51L * 1024 * 1024
        assertEquals(SaveResult.Saved(dir.absolutePath, "copy.png"), saver.save(item.copy(sizeBytes = bytes.size.toLong())))
    }

    @Test
    fun filesAreSavedLikeImages() = runTest {
        val pdf = "%PDF-1.7 test".encodeToByteArray()
        files.files["f/Report.pdf"] = pdf
        choice = File(dir, "Report.pdf")
        val file = Item("f", 1, DeviceSource.PHONE, ItemType.FILE, fileName = "Report.pdf", localPath = "f/Report.pdf", fileStatus = FileStatus.READY)
        assertEquals(SaveResult.Saved(dir.absolutePath, "Report.pdf"), saver.save(file))
        assertEquals(listOf("Report.pdf"), suggested)
        assertContentEquals(pdf, File(dir, "Report.pdf").readBytes())
    }
}