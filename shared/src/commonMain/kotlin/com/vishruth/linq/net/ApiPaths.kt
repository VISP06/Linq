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
    const val VERIFY = "$BASE/verify"

    /** Query parameters of `GET /items`. */
    const val PARAM_AFTER_SEQ = "afterSeq"
    const val PARAM_LIMIT = "limit"

    /** Query parameter of `GET /verify`: the phone's random challenge, Base64URL. */
    const val PARAM_NONCE = "nonce"

    /** Header of `GET /verify`: the phone's device id (no token is ever sent to an unverified host). */
    const val HEADER_DEVICE_ID = "X-Linq-Device-Id"

    /** Optional header on the WebSocket upgrade with the phone's current name. */
    const val HEADER_DEVICE_NAME = "X-Linq-Device-Name"

    fun item(id: String): String = "$ITEMS/$id"

    fun itemFile(id: String): String = "$ITEMS/$id/file"
}
