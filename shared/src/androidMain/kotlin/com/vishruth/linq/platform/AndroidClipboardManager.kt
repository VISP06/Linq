package com.vishruth.linq.platform

import android.content.ClipData
import android.content.Context
import android.content.ClipboardManager as SystemClipboardManager

class AndroidClipboardManager(context: Context) : ClipboardManager {
    private val appContext = context.applicationContext

    override fun copyText(text: String): Boolean {
        val manager = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? SystemClipboardManager
            ?: return false
        return try {
            manager.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, text))
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private companion object {
        const val CLIP_LABEL = "Linq"
    }
}
