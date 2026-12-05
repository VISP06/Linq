package com.vishruth.linq.data

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

/** Applies the shared driver and dispatcher settings to a platform-specific [builder]. */
fun buildLinqDatabase(builder: RoomDatabase.Builder<LinqDatabase>): LinqDatabase =
    builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
