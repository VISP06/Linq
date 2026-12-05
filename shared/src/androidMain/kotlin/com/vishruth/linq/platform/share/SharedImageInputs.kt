package com.vishruth.linq.platform.share

import java.io.InputStream
import kotlinx.io.asSource
import kotlinx.io.buffered

/** Wraps a content-resolver stream (null when it could not be opened) for [SharedImageImporter]. */
fun sharedImageInput(displayName: String?, stream: InputStream?): SharedImageInput =
    SharedImageInput(displayName, stream?.asSource()?.buffered())
