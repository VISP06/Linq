package com.vishruth.linq.platform

actual fun defaultDeviceName(): String = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() } ?: "Windows PC"
