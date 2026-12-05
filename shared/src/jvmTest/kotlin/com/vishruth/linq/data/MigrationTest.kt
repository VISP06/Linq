package com.vishruth.linq.data

import androidx.room.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.vishruth.linq.core.Clock
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Opens a database file that was created with the version 1 schema and lets Room migrate it through 2 to 3. */
class MigrationTest {
    private val v1IdentityHash = "8fed2d5b1872c956658c2bf4710da953"

    private fun createVersion1Database(path: String) {
        val connection = BundledSQLiteDriver().open(path)
        try {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `items` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`source` TEXT NOT NULL, `type` TEXT NOT NULL, `text` TEXT, `fileName` TEXT, `mimeType` TEXT, " +
                    "`sizeBytes` INTEGER, `localPath` TEXT, `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_items_createdAt` ON `items` (`createdAt`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_items_syncStatus` ON `items` (`syncStatus`)")
            connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            connection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '$v1IdentityHash')")
            insertV1Item(connection, "late", 300, "PHONE", "TEXT", "third", "PENDING")
            insertV1Item(connection, "early", 100, "LAPTOP", "LINK", "https://example.com", "SYNCED")
            insertV1Item(connection, "mid", 200, "PHONE", "TEXT", "second", "FAILED")
            connection.execSQL("PRAGMA user_version = 1")
        } finally {
            connection.close()
        }
    }

    private fun insertV1Item(
        connection: SQLiteConnection,
        id: String,
        createdAt: Long,
        source: String,
        type: String,
        text: String,
        status: String,
    ) {
        connection.execSQL(
            "INSERT INTO items (id, createdAt, source, type, text, syncStatus) " +
                "VALUES ('$id', $createdAt, '$source', '$type', '$text', '$status')",
        )
    }

    @Test
    fun autoMigrationKeepsRowsAndAddsSyncColumnsAndPairedDevices() = runTest {
        val dir = Files.createTempDirectory("linq-migration").toFile()
        try {
            val path = dir.resolve("linq.db").absolutePath
            createVersion1Database(path)

            val db = buildLinqDatabase(Room.databaseBuilder<LinqDatabase>(path))
            try {
                val files = FakeFileStore()
                val desktop = RoomItemRepository(db.itemDao(), files, Clock { 1_000L }, zoneId = { "UTC" }, assignsSeq = true)

                val migrated = db.itemDao().getLive().associateBy { it.id }
                assertEquals(3, migrated.size)
                assertTrue(migrated.values.all { it.syncSeq == null && it.deletedAt == null && !it.localOnly })
                assertEquals("second", migrated.getValue("mid").text)
                assertEquals("FAILED", migrated.getValue("mid").syncStatus)

                assertEquals(3, desktop.backfillSeq())
                assertEquals(listOf("early", "mid", "late"), desktop.itemsAfterSeq(0, 10).map { it.id })
                assertEquals(listOf(1L, 2L, 3L), desktop.itemsAfterSeq(0, 10).map { it.syncSeq })

                val devices = RoomPairedDeviceRepository(db.pairedDeviceDao())
                devices.pair("d1", "Pixel", "hash", 5)
                assertEquals(1, devices.getAll().size)
                assertNull(desktop.get("missing"))
            } finally {
                db.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
