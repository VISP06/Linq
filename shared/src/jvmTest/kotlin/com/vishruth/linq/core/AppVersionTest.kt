package com.vishruth.linq.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `linq.version` in gradle.properties is the only place the version is written. [BuildInfo.VERSION] is generated from
 * it at build time; the Android versionName, the installers and the server's `/health` all read the same value.
 */
class AppVersionTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "gradle.properties").exists() }

    private fun read(path: String) = File(root, path).readText()

    @Test
    fun theGeneratedVersionIsTheOneInGradleProperties() {
        val fromFile = Regex("""(?m)^linq\.version=(.+)$""").find(read("gradle.properties"))?.groupValues?.get(1)?.trim()
        assertEquals(fromFile, BuildInfo.VERSION)
        assertEquals(System.getProperty("linq.version"), BuildInfo.VERSION)
        assertTrue(Regex("""\d+\.\d+\.\d+""").matches(BuildInfo.VERSION), "not X.Y.Z: ${BuildInfo.VERSION}")
    }

    @Test
    fun androidDesktopInstallersAndTheServerAllUseTheSameValue() {
        val android = read("androidApp/build.gradle.kts")
        assertTrue(android.contains("""providers.gradleProperty("linq.version")"""), "Android versionName must come from linq.version")
        assertTrue(android.contains("versionName = linqVersion"), "Android versionName")
        assertTrue(read("desktopApp/build.gradle.kts").contains("""packageVersion = providers.gradleProperty("linq.version").get()"""))
        assertTrue(read("shared/src/jvmMain/kotlin/com/vishruth/linq/net/server/LinqServerModule.kt").contains("version = BuildInfo.VERSION"))
    }
}
