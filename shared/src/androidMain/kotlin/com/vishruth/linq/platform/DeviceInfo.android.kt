package com.vishruth.linq.platform

import android.os.Build

actual fun defaultDeviceName(): String = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android phone"
