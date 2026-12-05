package com.vishruth.linq.app

import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.core.SystemClock
import com.vishruth.linq.data.DesktopData
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.platform.DesktopClipboardManager
import com.vishruth.linq.platform.DesktopUriOpener
import com.vishruth.linq.platform.defaultDeviceName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

object DesktopAppContainer {
    /** Builds the container with the default `%APPDATA%\Linq` data directory. */
    fun create(debugTools: Boolean): AppContainer {
        val dispatchers = DefaultAppDispatchers
        val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
        return AppContainer(
            database = DesktopData.createDatabase(),
            fileStore = DesktopData.createFileStore(dispatchers),
            settings = SettingsStore(DesktopData.createSettingsDataStore(scope), defaultDeviceName()),
            clipboard = DesktopClipboardManager(),
            uriOpener = DesktopUriOpener(),
            clock = SystemClock,
            dispatchers = dispatchers,
            scope = scope,
            localSource = DeviceSource.LAPTOP,
            debugTools = debugTools,
            sendOnEnter = true,
        )
    }
}
