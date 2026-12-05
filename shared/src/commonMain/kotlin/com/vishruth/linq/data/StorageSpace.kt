package com.vishruth.linq.data

/**
 * Usable bytes on the volume that holds [path] (or its nearest existing parent folder), or null when no part of
 * the path exists or the size cannot be read.
 */
expect fun usableSpaceBytes(path: String): Long?
