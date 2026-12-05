package com.vishruth.linq.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** The server reports [Constants.APP_VERSION]; the installers use `linq.version` from gradle.properties. */
class AppVersionTest {
    @Test
    fun theCodeVersionMatchesTheBuildVersion() {
        assertEquals(System.getProperty("linq.version"), Constants.APP_VERSION)
    }
}