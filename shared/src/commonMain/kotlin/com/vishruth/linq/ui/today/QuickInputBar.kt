package com.vishruth.linq.ui.today

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassBlur
import com.vishruth.linq.ui.theme.GlassIconButton
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.GlassSurface
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.mono
import com.vishruth.linq.ui.theme.pressScaled
import com.vishruth.linq.ui.theme.rememberPressScale
import com.vishruth.linq.ui.theme.Spacing

private const val MAX_INPUT_LINES = 4

/**
 * The floating compose pill: text field and send button on frosted glass. Pads itself for the system bars and
 * keyboard, so it can be used as a bottom bar. When [sendOnEnter] is true, Enter sends and Shift+Enter inserts a
 * newline. [onAddFiles] adds a paperclip button in front (desktop).
 */
@Composable
fun QuickInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    sendOnEnter: Boolean,
    modifier: Modifier = Modifier,
    onAddFiles: (() -> Unit)? = null,
) {
    val colors = LocalLinqColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = GlassShapes.bar,
            fill = colors.barFill,
            blur = GlassBlur.LARGE,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                val focusManager = LocalFocusManager.current
                onAddFiles?.let { onClick -> GlassIconButton(LinqIcons.AttachFile, Strings.ADD_FILES, onClick) }
                TextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            val isPlainEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                            when {
                                sendOnEnter && isPlainEnter && !event.isShiftPressed -> {
                                    if (event.type == KeyEventType.KeyDown) onSend()
                                    true
                                }
                                // Tab leaves the multi-line field (instead of typing a tab), so keyboard users are never stuck.
                                event.key == Key.Tab && !event.isCtrlPressed -> {
                                    if (event.type == KeyEventType.KeyDown) {
                                        focusManager.moveFocus(if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next)
                                    }
                                    true
                                }
                                else -> false
                            }
                        },
                    textStyle = MaterialTheme.mono.field,
                    placeholder = { Text(Strings.INPUT_HINT, style = MaterialTheme.typography.bodyLarge) },
                    maxLines = MAX_INPUT_LINES,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = colors.text,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                        focusedPlaceholderColor = colors.textSecondary,
                        unfocusedPlaceholderColor = colors.textSecondary,
                    ),
                )
                SendButton(enabled = text.isNotBlank(), onSend = onSend)
            }
        }
    }
}

/** The round glass send button; it dims when there is nothing to send. */
@Composable
private fun SendButton(enabled: Boolean, onSend: () -> Unit) {
    val colors = LocalLinqColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    FilledIconButton(
        onClick = onSend,
        enabled = enabled,
        modifier = Modifier.pressScaled(scale),
        interactionSource = interaction,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = colors.buttonFillProminentActive,
            contentColor = colors.text,
            disabledContainerColor = colors.buttonFill,
            disabledContentColor = colors.textMuted,
        ),
    ) {
        Icon(LinqIcons.Send, contentDescription = Strings.SEND)
    }
}
