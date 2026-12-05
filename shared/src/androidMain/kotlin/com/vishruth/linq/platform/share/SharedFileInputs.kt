package com.vishruth.linq.platform.share

import java.io.InputStream
import kotlinx.io.asSource
import kotlinx.io.buffered

/** Wraps a content-resolver stream (null when it could not be opened) for [SharedFileImporter]. */
fun sharedFileInput(displayName: String?, mimeType: String?, stream: InputStream?): SharedFileInput =
    SharedFileInput(displayName, mimeType, stream?.asSource()?.buffered())
