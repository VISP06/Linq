package com.vishruth.linq

import android.app.Application
import android.content.pm.ApplicationInfo
import com.vishruth.linq.app.AndroidAppContainer
import com.vishruth.linq.app.AndroidAppGraph
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.Logger
import com.vishruth.linq.notify.IncomingNotifier
import com.vishruth.linq.notify.NotificationChannels
import com.vishruth.linq.sync.SyncServiceController

/** Builds the object graph once per process, before any activity, service or receiver runs. */
class LinqApplication : Application() {
    lateinit var graph: AndroidAppGraph
        private set
    lateinit var serviceController: SyncServiceController
        private set
    lateinit var storagePermission: ActivityStoragePermission
        private set
    val logger: Logger = ConsoleLogger

    override fun onCreate() {
        super.onCreate()
        val isDebuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        storagePermission = ActivityStoragePermission(this)
        graph = AndroidAppContainer.create(this, debugTools = isDebuggable, storagePermission = storagePermission)
        val container = graph.container
        val pairing = requireNotNull(container.phonePairing) { "the phone container has a pairing repository" }
        NotificationChannels.create(this)

        val visibility = AppVisibility(onBecameVisible = { serviceController.ensureRunning() })
        registerActivityLifecycleCallbacks(visibility)
        serviceController = SyncServiceController(this, pairing, visibility.isVisible, container.scope, logger)

        container.start()
        serviceController.start()
        IncomingNotifier(this, graph.sync, pairing, visibility.isVisible, container.scope).start()
    }
}
