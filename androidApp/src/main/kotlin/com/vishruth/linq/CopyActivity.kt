package com.vishruth.linq

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.vishruth.linq.ui.Strings
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Invisible activity behind the notification's Copy action. It reads the item from the database (the text is
 * never put into the PendingIntent), copies it, cancels the notification and finishes.
 */
class CopyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, NO_NOTIFICATION)
        if (itemId == null) {
            finish()
            return
        }
        val container = (application as LinqApplication).graph.container
        lifecycleScope.launch {
            val text = withContext(container.dispatchers.io) { container.repository.get(itemId)?.text }
            val copied = text != null && container.clipboard.copyText(text)
            Toast.makeText(applicationContext, if (copied) Strings.COPIED else Strings.COPY_FAILED, Toast.LENGTH_SHORT).show()
            if (notificationId != NO_NOTIFICATION) NotificationManagerCompat.from(applicationContext).cancel(notificationId)
            finish()
        }
    }

    companion object {
        private const val EXTRA_ITEM_ID = "com.vishruth.linq.extra.ITEM_ID"
        private const val EXTRA_NOTIFICATION_ID = "com.vishruth.linq.extra.NOTIFICATION_ID"
        private const val NO_NOTIFICATION = -1

        fun intent(context: Context, itemId: String, notificationId: Int): Intent =
            Intent(context, CopyActivity::class.java)
                .putExtra(EXTRA_ITEM_ID, itemId)
                .putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
