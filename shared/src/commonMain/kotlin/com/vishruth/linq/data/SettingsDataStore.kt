package com.vishruth.linq.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import okio.Path.Companion.toPath

internal const val SETTINGS_FILE_NAME = "settings.preferences_pb"

/** Creates the preferences DataStore at [filePath]. Only one instance may exist per file. */
fun createSettingsDataStore(filePath: String, scope: CoroutineScope): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(scope = scope, produceFile = { filePath.toPath() })
