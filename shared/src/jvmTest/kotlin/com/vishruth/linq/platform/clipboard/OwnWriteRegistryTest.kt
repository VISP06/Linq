package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.Clock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OwnWriteRegistryTest {
    private var now = 0L
    private val registry = OwnWriteRegistry(Clock { now })

    @Test
    fun recordedTextIsOwnForThreeSeconds() {
        registry.record("hello")
        assertTrue(registry.isOwn(sha256Of("hello")))
        assertFalse(registry.isOwn(sha256Of("other")))
        now = 2_999
        assertTrue(registry.isOwn(sha256Of("hello")))
        now = 3_000
        assertFalse(registry.isOwn(sha256Of("hello")))
    }

    @Test
    fun hashesAreSha256Hex() {
        assertTrue(sha256Of("abc") == "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    }
}
