package com.vishruth.linq.ui

import com.vishruth.linq.ui.format.formatPin
import kotlin.test.Test
import kotlin.test.assertEquals

class PinFormatTest {

    @Test
    fun groupsSixDigitsAsThreeAndThree() {
        assertEquals("123 456", formatPin("123456"))
        assertEquals("000 007", formatPin("000007"))
    }

    @Test
    fun leavesOtherLengthsAlone() {
        assertEquals("12345", formatPin("12345"))
        assertEquals("", formatPin(""))
    }

    @Test
    fun countdownIsMinutesAndPaddedSeconds() {
        assertEquals("Expires in 2:00", Strings.pinExpiresIn(120))
        assertEquals("Expires in 0:05", Strings.pinExpiresIn(5))
        assertEquals("Expires in 1:30", Strings.pinExpiresIn(90))
    }
}
