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
    private val saver = DesktopFileSaver(files, picker, Dispatchers.Unconfined, ConsoleLogger)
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
        assertEquals(SaveResult.Saved(dir.absolutePath), result)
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
}
