package com.vishruth.linq.ui.format

import kotlin.math.roundToLong

private val units = listOf("B", "KB", "MB", "GB")
private const val STEP = 1024.0

/** Readable size with one decimal, using 1024-based units, for example `512 B`, `1.4 MB`. */
fun formatFileSize(bytes: Long): String {
    if (bytes < STEP) return "${maxOf(bytes, 0L)} B"
    var value = bytes.toDouble()
    var unit = 0
    while (value >= STEP && unit < units.lastIndex) {
        value /= STEP
        unit++
    }
    var tenths = (value * 10).roundToLong()
    if (tenths >= (STEP * 10).toLong() && unit < units.lastIndex) {
        tenths = 10
        unit++
    }
    return "${tenths / 10}.${tenths % 10} ${units[unit]}"
}
