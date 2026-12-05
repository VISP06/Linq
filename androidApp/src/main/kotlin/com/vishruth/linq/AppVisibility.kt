package com.vishruth.linq

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tracks whether any Linq activity is started (visible), and calls [onBecameVisible] when the first one starts. */
class AppVisibility(private val onBecameVisible: () -> Unit) : Application.ActivityLifecycleCallbacks {
    private var started = 0
    private val mutableVisible = MutableStateFlow(false)

    val isVisible: StateFlow<Boolean> = mutableVisible.asStateFlow()

    override fun onActivityStarted(activity: Activity) {
        started++
        if (started == 1) {
            mutableVisible.value = true
            onBecameVisible()
        }
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        if (started == 0) mutableVisible.value = false
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
