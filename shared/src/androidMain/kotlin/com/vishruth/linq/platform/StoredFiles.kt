package com.vishruth.linq.platform

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.vishruth.linq.data.AndroidData
import java.io.File
import java.io.IOException

/** Maps stored item paths to files and FileProvider `content://` URIs (never `file://`). */
class StoredFiles(context: Context) {
    private val appContext = context.applicationContext
    private val root = AndroidData.filesRoot(appContext)
    private val authority = AndroidData.fileProviderAuthority(appContext)

    /** The file for a store-relative [path], or null when it would leave the store root or does not exist. */
    fun fileFor(path: String): File? = try {
        val rootDir = root.canonicalFile
        val file = File(rootDir, path).canonicalFile
        file.takeIf { it.path.startsWith(rootDir.path + File.separator) && it.isFile }
    } catch (_: IOException) {
        null
    }

    /** A content URI other apps can read when granted, or null when the file is missing. */
    fun contentUriFor(path: String): Uri? {
        val file = fileFor(path) ?: return null
        return try {
            FileProvider.getUriForFile(appContext, authority, file)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
