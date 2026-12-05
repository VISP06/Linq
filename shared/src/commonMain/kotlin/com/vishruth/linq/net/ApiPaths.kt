package com.vishruth.linq.net

import com.vishruth.linq.core.Constants

/** Route paths shared by the server and the client. */
object ApiPaths {
    const val BASE = Constants.API_PREFIX
    const val HEALTH = "$BASE/health"
    const val PAIR = "$BASE/pair"
    const val ME = "$BASE/me"
    const val ITEMS = "$BASE/items"
    const val WS = "$BASE/ws"

    /** Query parameters of `GET /items`. */
    const val PARAM_AFTER_SEQ = "afterSeq"
    const val PARAM_LIMIT = "limit"

    /** Optional header on the WebSocket upgrade with the phone's current name. */
    const val HEADER_DEVICE_NAME = "X-Linq-Device-Name"

    fun item(id: String): String = "$ITEMS/$id"

    fun itemFile(id: String): String = "$ITEMS/$id/file"
}
