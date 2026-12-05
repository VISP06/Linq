package com.vishruth.linq

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.vishruth.linq.platform.StoragePermission
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Asks for `WRITE_EXTERNAL_STORAGE` on Android 7 to 9 through the visible [MainActivity]. Android 10+ never needs
 * it. Without a visible activity (or when the user says no) the answer is false.
 */
class ActivityStoragePermission(context: Context) : StoragePermission {
    private val appContext = context.applicationContext
    private var launcher: ActivityResultLauncher<String>? = null
    private var pending: CompletableDeferred<Boolean>? = null

    /** Call from [ComponentActivity.onCreate]. The launcher is dropped when the activity is destroyed. */
    fun register(activity: ComponentActivity) {
        val registered = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pending?.complete(granted)
            pending = null
        }
        launcher = registered
        activity.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    if (launcher === registered) launcher = null
                    pending?.complete(false)
                    pending = null
                }
            },
        )
    }

    override suspend fun ensureGranted(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        if (isGranted()) return true
        return withContext(Dispatchers.Main) {
            val current = launcher ?: return@withContext false
            val answer = pending ?: CompletableDeferred<Boolean>().also {
                pending = it
                current.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            answer.await()
        }
    }

    private fun isGranted(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
}
