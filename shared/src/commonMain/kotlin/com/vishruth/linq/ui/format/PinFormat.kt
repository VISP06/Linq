package com.vishruth.linq.ui.format

/** Splits a 6-digit PIN into two groups of three, `123 456`, so it is easier to read and type. */
fun formatPin(pin: String): String =
    if (pin.length == 6) "${pin.substring(0, 3)} ${pin.substring(3)}" else pin
