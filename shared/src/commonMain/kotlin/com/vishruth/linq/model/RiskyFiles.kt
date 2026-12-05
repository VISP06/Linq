package com.vishruth.linq.model

/**
 * File types that can run code when opened. Only the last extension counts ("invoice.pdf.exe" is an exe).
 */
private val riskyExtensions = setOf(
    "exe", "msi", "bat", "cmd", "com", "scr", "pif", "ps1", "psm1", "vbs", "vbe", "js", "jse", "wsf", "wsh",
    "hta", "jar", "lnk", "reg", "dll", "cpl", "msc", "msp", "appx", "msix", "apk", "xapk",
)

private const val RTL_OVERRIDE = '\u202E'

/**
 * True when opening [fileName] directly could run code, so the UI hides Open and asks before Save. Also true for
 * names that try to hide their real type: a right-to-left override character, or spaces or dots right before the
 * extension or at the end ("photo.jpg   .exe", "run.bat.").
 */
fun isRiskyForOpen(fileName: String): Boolean {
    if (RTL_OVERRIDE in fileName) return true
    val name = fileName.substringAfterLast('/').substringAfterLast('\\')
    if (name != name.trimEnd(' ', '.')) return true
    val dot = name.lastIndexOf('.')
    if (dot < 0) return false
    if (dot > 0 && name[dot - 1] == ' ') return true
    return name.substring(dot + 1).trim().lowercase() in riskyExtensions
}
