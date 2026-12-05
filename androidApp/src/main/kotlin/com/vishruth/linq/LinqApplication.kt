package com.vishruth.linq

import android.app.Application
import android.content.pm.ApplicationInfo
import com.vishruth.linq.app.AndroidAppContainer
import com.vishruth.linq.app.AppContainer

class LinqApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val isDebuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        container = AndroidAppContainer.create(this, debugTools = isDebuggable)
        container.start()
    }
}
