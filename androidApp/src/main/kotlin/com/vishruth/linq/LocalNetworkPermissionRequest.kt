package com.vishruth.linq

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.vishruth.linq.app.AppContainer
import com.vishruth.linq.platform.LocalNetworkAccess
import com.vishruth.linq.ui.Strings

/**
 * Android 17+: asks for the local network permission ("Nearby devices") when the app opens without it, because
 * pairing, sync and discovery all talk to the laptop on the local network. A refusal shows a short explanation;
 * the app keeps working for local-only use and asks again on the next start.
 */
@Composable
fun LocalNetworkPermissionRequest(container: AppContainer) {
    if (!LocalNetworkAccess.isRequired) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            container.connection.kick()
        } else {
            Toast.makeText(context, Strings.LOCAL_NETWORK_DENIED, Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(Unit) {
        if (!LocalNetworkAccess.isGranted(context)) launcher.launch(LocalNetworkAccess.PERMISSION)
    }
}
