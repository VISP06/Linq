package com.vishruth.linq.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.GlassIconButton
import com.vishruth.linq.ui.theme.GlassPill
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

/**
 * Full-window preview of a stored image (down-sampled to at most 2048 px) on the frosted paper modal surface.
 * Back, Escape, a tap or the close pill dismisses it; the image eases in once decoded.
 */
@Composable
fun ImagePreviewDialog(path: String, loader: ThumbnailLoader, onDismiss: () -> Unit) {
    val colors = LocalLinqColors.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) { value = loader.loadPreview(path) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.glassModal)
                .clickable(onClick = onDismiss)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image == null) CircularProgressIndicator(color = colors.ink)
            AnimatedVisibility(visible = image != null, enter = fadeIn() + scaleIn(initialScale = INITIAL_SCALE)) {
                image?.let {
                    Image(
                        bitmap = it,
                        contentDescription = Strings.IMAGE_PREVIEW,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(Spacing.xl).clip(GlassShapes.card),
                    )
                }
            }
            GlassPill(modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.sm), contentPadding = PaddingValues()) {
                GlassIconButton(LinqIcons.Close, Strings.CLOSE, onDismiss)
            }
        }
    }
}

private const val INITIAL_SCALE = 0.96f