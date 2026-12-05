package com.vishruth.linq.data

import java.io.File

actual fun usableSpaceBytes(path: String): Long? {
    var dir: File? = File(path).absoluteFile
    while (dir != null && !dir.exists()) dir = dir.parentFile
    return dir?.let { existing -> runCatching { existing.usableSpace }.getOrNull() }
}

actual fun lastModifiedMillis(path: String): Long? = File(path).takeIf { it.exists() }?.lastModified()
