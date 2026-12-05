package com.vishruth.linq.data

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(
    entities = [ItemEntity::class, PairedDeviceEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = Migration3To4::class),
    ],
)
@ConstructedBy(LinqDatabaseConstructor::class)
abstract class LinqDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao

    abstract fun pairedDeviceDao(): PairedDeviceDao
}

expect object LinqDatabaseConstructor : RoomDatabaseConstructor<LinqDatabase> {
    override fun initialize(): LinqDatabase
}
