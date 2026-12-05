package com.vishruth.linq.data

/** Outcome of [ItemRepository.applyRemote]. */
enum class ApplyResult {
    /** The item was inserted or its stored state changed. */
    APPLIED,

    /** Nothing changed: the item was already known, or a tombstone took precedence. */
    UNCHANGED,
}
