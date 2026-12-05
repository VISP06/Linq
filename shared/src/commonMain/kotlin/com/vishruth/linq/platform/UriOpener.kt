package com.vishruth.linq.platform

/** Opens a web link in the default browser of the host platform. */
interface UriOpener {
    /** Opens [uri] if it is an http(s) link. Returns false if it was rejected or nothing could handle it. */
    fun open(uri: String): Boolean
}
