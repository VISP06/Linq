package com.vishruth.linq

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter

private val TRAY_BACKGROUND = Color(0xFF2F5BEA)
private val TRAY_FOREGROUND = Color(0xFFFFFFFF)

/** Placeholder tray icon drawn in code (a rounded square with an "L"). M14 replaces it with the real icon asset. */
fun linqTrayIcon(): Painter = LinqTrayIconPainter

private object LinqTrayIconPainter : Painter() {
    override val intrinsicSize: Size = Size(32f, 32f)

    override fun DrawScope.onDraw() {
        val unit = size.minDimension / 32f
        drawRoundRect(color = TRAY_BACKGROUND, cornerRadius = CornerRadius(7f * unit))
        drawRect(color = TRAY_FOREGROUND, topLeft = Offset(10f * unit, 7f * unit), size = Size(4.5f * unit, 18f * unit))
        drawRect(color = TRAY_FOREGROUND, topLeft = Offset(10f * unit, 20.5f * unit), size = Size(13f * unit, 4.5f * unit))
    }
}
