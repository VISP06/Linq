package com.vishruth.linq.app

import androidx.room.Room
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.TestDispatchers
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.data.LocalFileStore
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.buildLinqDatabase
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CleanupServiceTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val start = System.currentTimeMillis()
    private var now = start
    private lateinit var rootDir: File
    private lateinit var db: LinqDatabase
    private lateinit var repo: RoomItemRepository
    private lateinit var store: LocalFileStore

    @BeforeTest
    fun setUp() {
        rootDir = Files.createTempDirectory("linq-cleanup").toFile()
        store = LocalFileStore(rootDir.absolutePath, TestDispatchers)
        db = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        repo = RoomItemRepository(db.itemDao(), store, Clock { now }, zoneId = { "UTC" })
    }

    @AfterTest
    fun tearDown() {
        db.close()
        rootDir.deleteRecursively()
    }

    private fun text(id: String, createdAt: Long) =
        Item(id = id, createdAt = createdAt, source = DeviceSource.LAPTOP, type = ItemType.TEXT, text = "text $id")

    private fun file(id: String, createdAt: Long, withBytes: Boolean = true) = Item(
        id = id, createdAt = createdAt, source = DeviceSource.PHONE, type = ItemType.FILE, fileName = "a.bin",
        localPath = if (withBytes) "$id/a.bin" else null,
        fileStatus = if (withBytes) FileStatus.NONE else FileStatus.MISSING,
    )

    /** Writes `<id>/a.bin` directly on disk and dates the folder [ageMillis] back. */
    private fun folder(id: String, ageMillis: Long): File {
        val dir = File(rootDir, id).apply { mkdirs() }
        File(dir, "a.bin").writeBytes(byteArrayOf(1, 2, 3))
        dir.setLastModified(start - ageMillis)
        return dir
    }

    private fun service(scope: CoroutineScope) = CleanupService(repo, store, Clock { now }, scope, ConsoleLogger)

    @Test
    fun purgesExpiredRowsTombstonesAndTheirFilesButNotFreshOnes() = runTest {
        repo.insert(text("old-text", now - 8 * day))
        repo.insert(text("fresh-text", now - 6 * day))
        repo.insert(file("old-file", now - 8 * day))
        val oldFolder = folder("old-file", 8 * day)
        repo.insert(text("old-tombstone", now - 9 * day))
        now = start - 8 * day
        repo.delete("old-tombstone")
        repo.insert(text("recent-tombstone", start - 2 * day))
        now = start - day
        repo.delete("recent-tombstone")
        now = start

        val report = service(backgroundScope).runNow()

        assertEquals(3, report.expiredRows)
        assertNull(repo.get("old-text"))
        assertNull(repo.get("old-file"))
        assertNull(repo.get("old-tombstone"))
        assertNotNull(repo.get("fresh-text"))
        assertTrue(assertNotNull(repo.get("recent-tombstone")).isDeleted)
        assertFalse(File(oldFolder, "a.bin").exists())
    }

    @Test
    fun purgesFileRowsThatNeverGotTheirBytesAfterADay() = runTest {
        repo.insert(file("stale-upload", now - 2 * day, withBytes = false))
        repo.insert(file("young-upload", now - hour, withBytes = false))
        repo.insert(file("awaiting-download", now - 2 * day, withBytes = false).copy(syncSeq = 7, syncStatus = SyncStatus.SYNCED))

        val report = service(backgroundScope).runNow()

        assertEquals(1, report.staleRows)
        assertNull(repo.get("stale-upload"))
        assertNotNull(repo.get("young-upload"))
        assertNotNull(repo.get("awaiting-download"))
    }

    @Test
    fun deletesOrphanFoldersOlderThanADayAndKeepsOwnedOrYoungOnes() = runTest {
        val orphan = folder("orphan-old", 2 * day)
        val young = folder("orphan-young", hour)
        repo.insert(file("owned", now - 3 * day))
        val owned = folder("owned", 3 * day)
        repo.insert(file("incoming", now - hour, withBytes = false))
        val incoming = folder("incoming", 2 * day)

        val report = service(backgroundScope).runNow()

        assertEquals(1, report.orphanFolders)
        assertFalse(orphan.exists())
        assertTrue(young.exists())
        assertTrue(File(owned, "a.bin").exists())
        assertTrue(incoming.exists())
    }

    @Test
    fun sweepsStaleTempFilesOnly() = runTest {
        val tmp = File(rootDir, ".tmp").apply { mkdirs() }
        val stale = File(tmp, "x.part").apply { writeBytes(byteArrayOf(1)) }
        stale.setLastModified(start - 2 * day)
        val active = File(tmp, "y.part").apply { writeBytes(byteArrayOf(1)) }

        val report = service(backgroundScope).runNow()

        assertEquals(1, report.tempFiles)
        assertFalse(stale.exists())
        assertTrue(active.exists())
        assertTrue(tmp.exists())
    }

    @Test
    fun startRunsAtOnceAndThenEveryDay() = runTest {
        val fakeRepo = FakeItemRepository()
        val cleanup = CleanupService(fakeRepo, FakeFileStore(), Clock { now }, backgroundScope, ConsoleLogger)
        cleanup.start()
        runCurrent()
        assertEquals(listOf(CleanupService.RETENTION_DAYS), fakeRepo.deleteOlderThanCalls)

        advanceTimeBy(CleanupService.INTERVAL_MILLIS - 1)
        runCurrent()
        assertEquals(1, fakeRepo.deleteOlderThanCalls.size)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(2, fakeRepo.deleteOlderThanCalls.size)

        cleanup.stop()
        advanceTimeBy(2 * CleanupService.INTERVAL_MILLIS)
        runCurrent()
        assertEquals(2, fakeRepo.deleteOlderThanCalls.size)
    }

    @Test
    fun runIfDueSkipsWhenTheLastRunIsRecent() = runTest {
        val fakeRepo = FakeItemRepository()
        val cleanup = CleanupService(fakeRepo, FakeFileStore(), Clock { now }, backgroundScope, ConsoleLogger)
        assertNotNull(cleanup.runIfDue())
        now += hour
        assertNull(cleanup.runIfDue())
        now += day
        assertNotNull(cleanup.runIfDue())
        assertEquals(2, fakeRepo.deleteOlderThanCalls.size)
    }

    @Test
    fun theFakeStoreSweepUsesFolderTimes() = runTest {
        val fakeRepo = FakeItemRepository()
        val files = FakeFileStore()
        files.files["gone/a.bin"] = byteArrayOf(1)
        files.files["kept/a.bin"] = byteArrayOf(1)
        files.folderTimes["gone"] = now - 2 * day
        files.folderTimes["kept"] = now - hour
        val report = CleanupService(fakeRepo, files, Clock { now }, backgroundScope, ConsoleLogger).runNow()
        assertEquals(1, report.orphanFolders)
        assertEquals(setOf("kept/a.bin"), files.files.keys)
    }
}