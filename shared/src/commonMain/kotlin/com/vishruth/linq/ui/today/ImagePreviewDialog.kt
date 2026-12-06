package com.vishruth.linq.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassBlur
import com.vishruth.linq.ui.theme.GlassDialogWindow
import com.vishruth.linq.ui.theme.glassEnter
import com.vishruth.linq.ui.theme.GlassIconButton
import com.vishruth.linq.ui.theme.GlassPill
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.GlassSurface
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing
/**
 * Full-window preview of a stored image (down-sampled to at most 2048 px) on a blurred glass panel over a dark scrim.
 * Back, Escape, a tap or the close pill dismisses it; the image eases in once decoded.
 */
@Composable
fun ImagePreviewDialog(path: String, loader: ThumbnailLoader, onDismiss: () -> Unit) {
    val colors = LocalLinqColors.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) { value = loader.loadPreview(path) }
    GlassDialogWindow(onDismiss) {
        GlassSurface(modifier = Modifier.fillMaxSize().padding(Spacing.sm), shape = GlassShapes.card, fill = colors.dialogFill, blur = GlassBlur.LARGE) {
            val image = bitmap
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (image == null) CircularProgressIndicator(color = colors.text)
                AnimatedVisibility(visible = image != null, enter = glassEnter(fadeIn() + scaleIn(initialScale = INITIAL_SCALE))) {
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
}

private const val INITIAL_SCALE = 0.96f
