package com.vishruth.linq.platform

import java.io.File

/** Hands a file to the operating system's default app. Throws [java.io.IOException] when no app is associated. */
fun interface DefaultAppLauncher {
    fun open(file: File)
}
