package com.vishruth.linq.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.vishruth.linq.core.AppDispatchers
import java.io.File
import kotlinx.coroutines.CoroutineScope

/** Locations and factories for desktop (Windows) data under `%APPDATA%\Linq`. */
object DesktopData {
    private const val APP_DIR = "Linq"
    private const val FALLBACK_DIR = ".linq"
    const val DATABASE_FILE_NAME = "linq.db"
    private const val LOGS_DIR = "logs"

    /** `%APPDATA%\Linq`, or `<user.home>\.linq` when `APPDATA` is missing or blank. */
    fun resolveDataDir(
        appData: String? = System.getenv("APPDATA"),
        userHome: String = System.getProperty("user.home"),
    ): File =
        if (appData.isNullOrBlank()) File(userHome, FALLBACK_DIR) else File(appData, APP_DIR)

    /** %APPDATA%\Linq\logs, where the desktop writes its rotating log file. */
    fun logsDir(dataDir: File = resolveDataDir()): File = File(dataDir, LOGS_DIR)

    fun createDatabase(dataDir: File = resolveDataDir()): LinqDatabase {
        dataDir.mkdirs()
        return buildLinqDatabase(Room.databaseBuilder<LinqDatabase>(File(dataDir, DATABASE_FILE_NAME).absolutePath))
    }

    fun createFileStore(dispatchers: AppDispatchers, dataDir: File = resolveDataDir()): FileStore =
        LocalFileStore(File(dataDir, "files").absolutePath, dispatchers)

    fun createSettingsDataStore(
        scope: CoroutineScope,
        dataDir: File = resolveDataDir(),
    ): DataStore<Preferences> {
        dataDir.mkdirs()
        return createSettingsDataStore(File(dataDir, SETTINGS_FILE_NAME).absolutePath, scope)
    }
}

