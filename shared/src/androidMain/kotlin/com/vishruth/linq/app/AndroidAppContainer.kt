package com.vishruth.linq.app

import android.content.Context
import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.core.SystemClock
import com.vishruth.linq.data.AndroidData
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.platform.AndroidClipboardManager
import com.vishruth.linq.platform.AndroidUriOpener
import com.vishruth.linq.platform.defaultDeviceName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

object AndroidAppContainer {
    /** Builds the container. Call from `Application.onCreate` and pass the application context. */
    fun create(context: Context, debugTools: Boolean): AppContainer {
        val dispatchers = DefaultAppDispatchers
        val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
        val appContext = context.applicationContext
        return AppContainer(
            database = AndroidData.createDatabase(appContext),
            fileStore = AndroidData.createFileStore(appContext, dispatchers),
            settings = SettingsStore(AndroidData.createSettingsDataStore(appContext, scope), defaultDeviceName()),
            clipboard = AndroidClipboardManager(appContext),
            uriOpener = AndroidUriOpener(appContext),
            clock = SystemClock,
            dispatchers = dispatchers,
            scope = scope,
            localSource = DeviceSource.PHONE,
            debugTools = debugTools,
            sendOnEnter = false,
        )
    }
}
