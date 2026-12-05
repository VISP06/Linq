package com.vishruth.linq.platform

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Android 17 (API 37) blocks local-network traffic (TCP to the laptop, mDNS) for apps targeting it unless the
 * runtime permission `ACCESS_LOCAL_NETWORK` (group "Nearby devices") is granted. Older versions need nothing.
 */
object LocalNetworkAccess {
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    const val SINCE_API = 37

    val isRequired: Boolean get() = Build.VERSION.SDK_INT >= SINCE_API

    fun isGranted(context: Context): Boolean =
        !isRequired || ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED
}
