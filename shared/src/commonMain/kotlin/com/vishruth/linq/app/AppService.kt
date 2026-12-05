package com.vishruth.linq.app

/** A long-running part of the app (for example the desktop server) that the container starts and stops. */
interface AppService {
    suspend fun start()

    fun stop()
}
