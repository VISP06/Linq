package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.Clock

/**
 * Remembers (by hash) the texts and images Linq itself put on the clipboard during the last [ttlMillis], so the clipboard
 * watcher does not capture them again (no copy loop). Thread-safe.
 */
class OwnWriteRegistry(private val clock: Clock, private val ttlMillis: Long = DEFAULT_TTL_MILLIS) {
    private val expiries = HashMap<String, Long>()

    @Synchronized
    fun record(text: String) {
        recordHash(sha256Of(text))
    }

    /** Records a hash directly, for example the pixel hash of an image Linq put on the clipboard. */
    @Synchronized
    fun recordHash(hash: String) {
        prune()
        expiries[hash] = clock.nowMillis() + ttlMillis
    }

    @Synchronized
    fun isOwn(hash: String): Boolean {
        prune()
        return expiries.containsKey(hash)
    }

    private fun prune() {
        val now = clock.nowMillis()
        expiries.entries.removeAll { it.value <= now }
    }

    companion object {
        const val DEFAULT_TTL_MILLIS = 3_000L
    }
}
