package com.vishruth.linq.model

/** Where the bytes of an IMAGE or FILE item are. TEXT and LINK items are always [NONE]. */
enum class FileStatus {
    /** Text item: no file. */
    NONE,

    /** The metadata is known but the bytes are not on this device yet. */
    MISSING,

    /** The bytes are stored locally. */
    READY,

    /** The bytes could not be transferred for a permanent reason (too large, wrong type). */
    FAILED,
}
