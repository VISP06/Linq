package com.vishruth.linq

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import com.vishruth.linq.notify.NotificationPermissionPrompt
import androidx.compose.ui.graphics.toArgb
import com.vishruth.linq.ui.App
import com.vishruth.linq.ui.theme.BackdropBase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

class MainActivity : ComponentActivity() {
    private val todayRequests = Channel<Unit>(Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Transparent bars with light icons: the screens always draw the near-black backdrop behind them.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(BackdropBase.toArgb()))
        handle(intent)

        val app = application as LinqApplication
        app.storagePermission.register(this)
        val container = app.graph.container
        setContent {
            App(container, todayRequests.receiveAsFlow())
            NotificationPermissionPrompt(container)
            LocalNetworkPermissionRequest(container)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_TODAY, false) == true) todayRequests.trySend(Unit)
    }

    companion object {
        private const val EXTRA_OPEN_TODAY = "com.vishruth.linq.extra.OPEN_TODAY"

        /** Opens (or brings back) the app on the Today screen. */
        fun openTodayIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_TODAY, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
