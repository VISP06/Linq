package com.vishruth.linq.data

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(entities = [ItemEntity::class], version = 1, exportSchema = true)
@ConstructedBy(LinqDatabaseConstructor::class)
abstract class LinqDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
}

expect object LinqDatabaseConstructor : RoomDatabaseConstructor<LinqDatabase> {
    override fun initialize(): LinqDatabase
}

