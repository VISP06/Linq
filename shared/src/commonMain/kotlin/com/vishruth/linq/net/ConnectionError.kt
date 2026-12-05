package com.vishruth.linq.net

/** Why the phone is not connected to its laptop, in words for Settings. */
enum class ConnectionError {
    /** The saved address does not answer, and the laptop was not found elsewhere. */
    HOST_UNREACHABLE,

    /** Something answered as the laptop but failed the `/verify` check (a different or fake server). */
    WRONG_SERVER,

    /** The phone has no network. */
    NETWORK_LOST,

    NOT_PAIRED,
}
