package com.vishruth.linq.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.GlassElevation
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.GlassSurface
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing
import java.io.File
import java.net.URI

/**
 * Accepts files dragged from Explorer onto the window and shows a "Drop files to send" overlay while they hover.
 * Dropped paths go to [onFilesDropped] (the shared import path, which skips folders and over-limit files).
 *
 * `Modifier.dragAndDropTarget` is stable in Compose Multiplatform 1.12; reading the dropped files
 * (`DragAndDropEvent.dragData()`, `DragData.FilesList`) is still `@ExperimentalComposeUiApi`, so only this file opts in.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FileDropArea(onFilesDropped: (List<String>) -> Unit, content: @Composable () -> Unit) {
    var hovering by remember { mutableStateOf(false) }
    val target = remember(onFilesDropped) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                hovering = true
            }

            override fun onExited(event: DragAndDropEvent) {
                hovering = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                hovering = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                hovering = false
                val files = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty().mapNotNull(::toPath)
                if (files.isNotEmpty()) onFilesDropped(files)
                return files.isNotEmpty()
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .dragAndDropTarget(shouldStartDragAndDrop = { it.dragData() is DragData.FilesList }, target = target),
    ) {
        content()
        AnimatedVisibility(visible = hovering, enter = fadeIn(), exit = fadeOut()) { DropOverlay() }
    }
}

@Composable
private fun DropOverlay() {
    LinqTheme {
        val colors = LocalLinqColors.current
        Box(
            modifier = Modifier.fillMaxSize().background(colors.glassModal).padding(Spacing.lg),
            contentAlignment = Alignment.Center,
        ) {
            GlassSurface(
                modifier = Modifier.fillMaxSize().border(Spacing.dropBorder, colors.ink, GlassShapes.card),
                shape = GlassShapes.card,
                elevation = GlassElevation.modal,
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(
                        imageVector = LinqIcons.AttachFile,
                        contentDescription = null,
                        tint = colors.ink,
                        modifier = Modifier.size(Spacing.emptyStateIcon),
                    )
                    Text(text = Strings.DROP_FILES, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                }
            }
        }
    }
}
/** A dropped `file:` URI as an absolute path, or null for anything else. */
private fun toPath(uri: String): String? = runCatching { File(URI(uri)).absolutePath }.getOrNull()

