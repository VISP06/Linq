package com.vishruth.linq.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

class AndroidUriOpener(context: Context) : UriOpener {
    private val appContext = context.applicationContext

    override fun open(uri: String): Boolean {
        if (!isWebLink(uri)) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            appContext.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
