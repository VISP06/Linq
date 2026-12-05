package com.vishruth.linq.data

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.vishruth.linq.model.FileStatus
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

/** Builds a version 3 database file with the SQL from `schemas/.../3.json` and lets Room migrate it to 4. */
class Migration3To4Test {
    private val v3IdentityHash = "35cbbaed8318fff1308e2a5166e57870"

    private fun createVersion3Database(path: String) {
        val connection = BundledSQLiteDriver().open(path)
        try {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `items` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `source` TEXT NOT NULL, " +
                    "`type` TEXT NOT NULL, `text` TEXT, `fileName` TEXT, `mimeType` TEXT, `sizeBytes` INTEGER, `localPath` TEXT, " +
                    "`syncStatus` TEXT NOT NULL, `syncSeq` INTEGER, `deletedAt` INTEGER, `localOnly` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`id`))",
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_items_createdAt` ON `items` (`createdAt`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_items_syncStatus` ON `items` (`syncStatus`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_items_syncSeq` ON `items` (`syncSeq`)")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `paired_devices` (`deviceId` TEXT NOT NULL, `deviceName` TEXT NOT NULL, " +
                    "`tokenHash` TEXT NOT NULL, `pairedAt` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL, PRIMARY KEY(`deviceId`))",
            )
            connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            connection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '$v3IdentityHash')")
            connection.execSQL(
                "INSERT INTO items (id, createdAt, source, type, text, syncStatus, syncSeq) VALUES ('t', 1, 'PHONE', 'TEXT', 'hi', 'SYNCED', 1)",
            )
            connection.execSQL(
                "INSERT INTO items (id, createdAt, source, type, fileName, mimeType, sizeBytes, localPath, syncStatus, localOnly) " +
                    "VALUES ('img', 2, 'LAPTOP', 'IMAGE', 'a.png', 'image/png', 10, 'img/a.png', 'SYNCED', 1)",
            )
            connection.execSQL("PRAGMA user_version = 3")
        } finally {
            connection.close()
        }
    }

    @Test
    fun textRowsBecomeNoneAndRowsWithAFileBecomeReady() = runTest {
        val dir = Files.createTempDirectory("linq-migration-v3").toFile()
        try {
            val path = dir.resolve("linq.db").absolutePath
            createVersion3Database(path)
            val db = buildLinqDatabase(Room.databaseBuilder<LinqDatabase>(path))
            try {
                val rows = db.itemDao().getLive().associateBy { it.id }
                assertEquals(FileStatus.NONE.name, rows.getValue("t").fileStatus)
                assertEquals(FileStatus.READY.name, rows.getValue("img").fileStatus)
                assertEquals("hi", rows.getValue("t").text)
                assertEquals(true, rows.getValue("img").localOnly)
            } finally {
                db.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
