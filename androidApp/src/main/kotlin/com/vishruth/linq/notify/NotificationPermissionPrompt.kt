package com.vishruth.linq.notify

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vishruth.linq.app.AppContainer
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.LinqTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Android 13+: once the phone is paired, explains why Linq wants notifications and then asks once. Whatever the
 * answer (including "don't ask again"), it is never shown again; Settings has a "Notifications are off" row.
 */
@Composable
fun NotificationPermissionPrompt(container: AppContainer) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val pairing = container.phonePairing ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shouldAsk by remember(container) {
        combine(pairing.pairingState, container.settings.notificationPromptDone) { state, done ->
            state is PairingState.Paired && !done
        }
    }.collectAsStateWithLifecycle(initialValue = false)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        scope.launch { container.settings.setNotificationPromptDone() }
    }
    val alreadyGranted = context.canPostNotifications()
    if (shouldAsk && alreadyGranted) {
        LaunchedEffect(Unit) { container.settings.setNotificationPromptDone() }
    }
    if (!shouldAsk || alreadyGranted) return
    LinqTheme {
        AlertDialog(
            onDismissRequest = { scope.launch { container.settings.setNotificationPromptDone() } },
            title = { Text(Strings.NOTIFICATION_PROMPT_TITLE) },
            text = { Text(Strings.NOTIFICATION_PROMPT_TEXT) },
            confirmButton = {
                TextButton(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(Strings.NOTIFICATION_PROMPT_ALLOW)
                }
            },
            dismissButton = {
                TextButton(onClick = { scope.launch { container.settings.setNotificationPromptDone() } }) {
                    Text(Strings.NOT_NOW)
                }
            },
        )
    }
}
