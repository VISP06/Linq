package com.vishruth.linq.app

import com.vishruth.linq.core.AppDispatchers
import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.debug.SampleData
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.UriOpener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

/**
 * Holds the app's long-lived dependencies. Each app shell builds one with platform inputs and passes it to `App`.
 *
 * @property localSource which device this app is (PHONE on Android, LAPTOP on desktop).
 * @property debugTools when true, sample-data actions are available in the UI.
 * @property sendOnEnter when true, Enter in the input field sends (desktop).
 * @property scope application-lifetime scope, cancelled by [close].
 */
class AppContainer(
    val database: LinqDatabase,
    val fileStore: FileStore,
    val settings: SettingsStore,
    val clipboard: ClipboardManager,
    val uriOpener: UriOpener,
    val clock: Clock,
    val dispatchers: AppDispatchers,
    val scope: CoroutineScope,
    val localSource: DeviceSource,
    val debugTools: Boolean,
    val sendOnEnter: Boolean,
) {
    val repository: ItemRepository =
        RoomItemRepository(database.itemDao(), fileStore, clock, assignsSeq = localSource == DeviceSource.LAPTOP)

    val sampleData: SampleData? = if (debugTools) SampleData(repository, fileStore, clock) else null

    fun close() {
        scope.cancel()
        database.close()
    }
}
