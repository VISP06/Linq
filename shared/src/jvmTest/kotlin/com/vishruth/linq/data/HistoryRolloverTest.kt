package com.vishruth.linq.data

import androidx.room.Room
import com.vishruth.linq.core.Clock
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Today and History follow the clock across midnight without re-subscribing (real time, short check interval). */
class HistoryRolloverTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val midnightUtcMar11 = 1_710_115_200_000L

    @Volatile
    private var now = midnightUtcMar11 + 2 * hour
    private lateinit var db: LinqDatabase
    private lateinit var repo: RoomItemRepository

    @BeforeTest
    fun setUp() {
        db = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        repo = RoomItemRepository(db.itemDao(), FakeFileStore(), Clock { now }, zoneId = { "UTC" }, dayCheckMillis = CHECK_MILLIS)
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    private fun item(id: String, createdAt: Long) =
        Item(id = id, createdAt = createdAt, source = DeviceSource.LAPTOP, type = ItemType.TEXT, text = "text $id")

    @Test
    fun historyHasOlderDaysNewestFirstWithoutTombstonesOrLocalOnly() = runTest {
        repo.insert(item("today", midnightUtcMar11 + hour))
        repo.insert(item("yesterday", midnightUtcMar11 - hour))
        repo.insert(item("last-week", midnightUtcMar11 - 6 * day))
        repo.insert(item("deleted", midnightUtcMar11 - 2 * hour))
        repo.delete("deleted")
        repo.insert(item("local", midnightUtcMar11 - 3 * hour).copy(localOnly = true))
        repo.insert(
            item("never-arrived", midnightUtcMar11 - 4 * hour).copy(
                type = ItemType.FILE, text = null, fileName = "a.pdf", fileStatus = FileStatus.MISSING,
                syncStatus = SyncStatus.SYNCED,
            ),
        )
        assertEquals(listOf("yesterday", "last-week"), repo.observeHistory().first().map { it.id })
        assertEquals(listOf("today"), repo.observeToday().first().map { it.id })
    }

    @Test
    fun todayRollsIntoHistoryAtMidnightWithoutResubscribing() = runTest {
        now = midnightUtcMar11 - 2_000
        repo.insert(item("late", midnightUtcMar11 - 5_000))
        withContext(Dispatchers.Default) {
            val today = MutableStateFlow<List<String>?>(null)
            val history = MutableStateFlow<List<String>?>(null)
            val todayJob = launch { repo.observeToday().collect { list -> today.value = list.map { it.id } } }
            val historyJob = launch { repo.observeHistory().collect { list -> history.value = list.map { it.id } } }
            withTimeout(WAIT_MILLIS) {
                today.first { it == listOf("late") }
                history.first { it == emptyList<String>() }
            }

            now = midnightUtcMar11 + 1_000
            withTimeout(WAIT_MILLIS) {
                today.first { it == emptyList<String>() }
                history.first { it == listOf("late") }
            }

            repo.insert(item("new-day", midnightUtcMar11 + 500))
            withTimeout(WAIT_MILLIS) { today.first { it == listOf("new-day") } }
            todayJob.cancel()
            historyJob.cancel()
        }
    }

    private companion object {
        const val CHECK_MILLIS = 20L
        const val WAIT_MILLIS = 5_000L
    }
}
