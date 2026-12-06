package com.vishruth.linq.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemanticVersionTest {
    private fun v(text: String) = requireNotNull(SemanticVersion.parse(text)) { "should parse: $text" }

    @Test
    fun parsesPlainAndPrefixedVersions() {
        assertEquals(SemanticVersion(1, 2, 3), v("1.2.3"))
        assertEquals(SemanticVersion(1, 2, 3), v("v1.2.3"))
        assertEquals(SemanticVersion(1, 2, 3), v("V1.2.3"))
        assertEquals(SemanticVersion(1, 2, 3), v("  v1.2.3 "))
        assertEquals(SemanticVersion(1, 2, 3, listOf("dev")), v("v1.2.3-dev"))
        assertEquals(SemanticVersion(1, 0, 0, listOf("rc", "1")), v("1.0.0-rc.1"))
        assertEquals(SemanticVersion(1, 2, 3), v("1.2.3+build.7"), "build metadata is ignored")
        assertEquals("1.2.3-dev", v("v1.2.3-dev").toString())
    }

    @Test
    fun unknownFormatsCannotBeCompared() {
        val bad = listOf(
            "", "v", "1", "1.2", "1.2.3.4", "latest", "release-1.2.3", "1.2.x", "01.2.3", "1.2.3-", "1.2.3-dev..1",
            "vv1.2.3", "1.2.-3", "99999999999.0.0", "1.2.3 beta",
        )
        bad.forEach { assertNull(SemanticVersion.parse(it), "should not parse: '$it'") }
        assertNull(SemanticVersion.parse(null))
    }

    @Test
    fun ordersNumericallyNotAsText() {
        assertTrue(v("v1.2.10") > v("v1.2.2"))
        assertTrue(v("1.10.0") > v("1.9.9"))
        assertTrue(v("2.0.0") > v("1.99.99"))
        assertEquals(0, v("v1.2.3").compareTo(v("1.2.3")))
    }

    @Test
    fun aPreReleaseIsBelowItsRelease() {
        assertTrue(v("1.2.3-dev") < v("1.2.3"))
        assertTrue(v("1.2.3-dev") > v("1.2.2"))
        assertTrue(v("1.0.0-alpha") < v("1.0.0-alpha.1"))
        assertTrue(v("1.0.0-alpha.1") < v("1.0.0-alpha.beta"))
        assertTrue(v("1.0.0-beta.2") < v("1.0.0-beta.11"))
        assertTrue(v("1.0.0-rc.1") < v("1.0.0"))
        assertEquals(0, v("1.0.0+a").compareTo(v("1.0.0+b")))
    }
}
