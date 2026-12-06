package com.vishruth.linq.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/**
 * A dialog window with a dark scrim (black 45%). A tap on the scrim dismisses it; [content] is laid out
 * over the whole window, inside the safe area.
 */
@Composable
internal fun GlassDialogWindow(onDismiss: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = glassDialogProperties()) {
        ClearDialogDim()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LocalLinqColors.current.scrim)
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

/** A centered glass dialog panel (24 dp corners, large backdrop blur) with a column of [content]. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    GlassDialogWindow(onDismiss) {
        GlassSurface(
            modifier = Modifier
                .padding(Spacing.xl)
                .widthIn(max = DIALOG_MAX_WIDTH.dp)
                .pointerInput(Unit) { detectTapGestures { } },
            shape = GlassShapes.dialog,
            fill = LocalLinqColors.current.dialogFill,
            blur = GlassBlur.LARGE,
        ) {
            Column(modifier = Modifier.padding(Spacing.xl), content = content)
        }
    }
}

private const val DIALOG_MAX_WIDTH = 440
