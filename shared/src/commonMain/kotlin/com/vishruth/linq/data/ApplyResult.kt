package com.vishruth.linq.data

/** Outcome of [ItemRepository.applyRemote]. */
enum class ApplyResult {
    /** The item was new on this device and has been stored. */
    INSERTED,

    /** The item already existed and its stored state changed (tombstone, acknowledged sequence). */
    APPLIED,

    /** Nothing changed: the item was already known (an echo or duplicate), or a tombstone took precedence. */
    UNCHANGED,
}
