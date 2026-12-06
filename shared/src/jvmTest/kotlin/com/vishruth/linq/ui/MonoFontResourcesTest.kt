package com.vishruth.linq.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import linq.shared.generated.resources.Res
import linq.shared.generated.resources.geist_mono_medium
import linq.shared.generated.resources.geist_mono_regular
import linq.shared.generated.resources.geist_mono_semibold
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.FontResource
import org.jetbrains.compose.resources.getFontResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment

/** The bundled Geist Mono files are packaged and are real TrueType fonts. */
@OptIn(ExperimentalResourceApi::class)
class MonoFontResourcesTest {
    private suspend fun bytes(font: FontResource) = getFontResourceBytes(getSystemResourceEnvironment(), font)

    @Test
    fun theThreeWeightsAreBundledAsTrueTypeFonts() = runTest {
        for (font in listOf(Res.font.geist_mono_regular, Res.font.geist_mono_medium, Res.font.geist_mono_semibold)) {
            val data = bytes(font)
            assertTrue(data.size > 100_000, "font is too small: ${data.size}")
            assertEquals(listOf<Byte>(0, 1, 0, 0), data.take(4), "not a TrueType font")
        }
    }

    @Test
    fun theLicenseIsPackagedNextToTheFonts() = runTest {
        val text = Res.readBytes("font/geist_mono_ofl.txt").decodeToString()
        assertTrue(text.contains("SIL OPEN FONT LICENSE Version 1.1"))
        assertTrue(text.contains("The Geist Project Authors"))
    }
}
