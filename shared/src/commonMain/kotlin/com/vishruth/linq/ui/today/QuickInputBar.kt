package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing

private const val MAX_INPUT_LINES = 4

/**
 * Text field and send button. Pads itself for the system bars and keyboard, so it can be used as a bottom bar.
 * When [sendOnEnter] is true, Enter sends and Shift+Enter inserts a newline. [onAddFiles] adds a paperclip button
 * in front (desktop).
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        val focusManager = LocalFocusManager.current
        onAddFiles?.let { onClick ->
            IconButton(onClick = onClick) { Icon(LinqIcons.AttachFile, contentDescription = Strings.ADD_FILES) }
        }
        OutlinedTextField(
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
            placeholder = { Text(Strings.INPUT_HINT) },
            maxLines = MAX_INPUT_LINES,
            shape = MaterialTheme.shapes.extraLarge,
        )
        FilledIconButton(onClick = onSend, enabled = text.isNotBlank()) {
            Icon(LinqIcons.Send, contentDescription = Strings.SEND)
        }
    }
}
