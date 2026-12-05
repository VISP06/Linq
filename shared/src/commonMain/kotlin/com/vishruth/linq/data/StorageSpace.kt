package com.vishruth.linq.data

/**
 * Usable bytes on the volume that holds [path] (or its nearest existing parent folder), or null when no part of
 * the path exists or the size cannot be read.
 */
expect fun usableSpaceBytes(path: String): Long?

/** Last change time of the file or folder at [path] in epoch millis, or null when it does not exist. */
expect fun lastModifiedMillis(path: String): Long?
