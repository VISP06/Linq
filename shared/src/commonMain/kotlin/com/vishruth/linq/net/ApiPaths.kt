package com.vishruth.linq.net

import com.vishruth.linq.core.Constants

/** Route paths shared by the server and the client. */
object ApiPaths {
    const val BASE = Constants.API_PREFIX
    const val HEALTH = "$BASE/health"
    const val PAIR = "$BASE/pair"
    const val ME = "$BASE/me"
}
