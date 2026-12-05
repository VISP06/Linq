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
    private const val FILES_DIR = "linq"

    fun createDatabase(context: Context): LinqDatabase {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath("linq.db")
        return buildLinqDatabase(Room.databaseBuilder<LinqDatabase>(appContext, dbFile.absolutePath))
    }

    /** Root of the item files, `filesDir/linq`. The FileProvider exposes only this folder. */
    fun filesRoot(context: Context): File = File(context.applicationContext.filesDir, FILES_DIR)

    /** Authority of the app's FileProvider (declared in the app manifest as `${applicationId}.fileprovider`). */
    fun fileProviderAuthority(context: Context): String = context.applicationContext.packageName + ".fileprovider"

    fun createFileStore(context: Context, dispatchers: AppDispatchers): FileStore =
        LocalFileStore(filesRoot(context).absolutePath, dispatchers)

    fun createSettingsDataStore(context: Context, scope: CoroutineScope): DataStore<Preferences> =
        createSettingsDataStore(File(context.applicationContext.filesDir, SETTINGS_FILE_NAME).absolutePath, scope)
}
