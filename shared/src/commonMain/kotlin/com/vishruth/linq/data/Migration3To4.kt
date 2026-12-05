package com.vishruth.linq.data

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Schema 3 -> 4 adds `fileStatus` (default NONE). Rows that already have a stored file are READY. */
class Migration3To4 : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL("UPDATE items SET fileStatus = 'READY' WHERE localPath IS NOT NULL")
    }
}
