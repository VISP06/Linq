package com.vishruth.linq.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.vishruth.linq.core.AppDispatchers
import java.io.File
import kotlinx.coroutines.CoroutineScope

/** Factories for Android data. A [Context] must be passed in explicitly by the app shell. */
object AndroidData {
    fun createDatabase(context: Context): LinqDatabase {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath("linq.db")
        return buildLinqDatabase(Room.databaseBuilder<LinqDatabase>(appContext, dbFile.absolutePath))
    }

    fun createFileStore(context: Context, dispatchers: AppDispatchers): FileStore =
        LocalFileStore(File(context.applicationContext.filesDir, "linq").absolutePath, dispatchers)

    fun createSettingsDataStore(context: Context, scope: CoroutineScope): DataStore<Preferences> =
        createSettingsDataStore(File(context.applicationContext.filesDir, SETTINGS_FILE_NAME).absolutePath, scope)
}
