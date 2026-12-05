package com.vishruth.linq.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.vishruth.linq.CopyActivity
import com.vishruth.linq.MainActivity
import com.vishruth.linq.R
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.net.client.SyncEngine
import com.vishruth.linq.platform.isWebLink
import com.vishruth.linq.platform.notify.ItemNotification
import com.vishruth.linq.platform.notify.NotificationPlan
import com.vishruth.linq.platform.notify.NotificationPlanner
import com.vishruth.linq.ui.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Shows notifications for items the laptop sends, as decided by [NotificationPlanner]. */
class IncomingNotifier(
    private val context: Context,
    private val sync: SyncEngine,
    private val pairing: PairingRepository,
    private val isAppVisible: StateFlow<Boolean>,
    private val scope: CoroutineScope,
) {
    private val manager = NotificationManagerCompat.from(context)
    private var activeIds = emptyList<Int>()

    fun start() {
        scope.launch(Dispatchers.Main) {
            sync.incoming.collect { batch ->
                val laptop = (pairing.pairingState.first() as? PairingState.Paired)?.info?.peerName ?: return@collect
                val plan = NotificationPlanner.plan(batch.items, laptop, isAppVisible.value, activeIds)
                activeIds = plan.activeIds
                post(plan)
            }
        }
    }

    private fun post(plan: NotificationPlan) {
        plan.cancelIds.forEach(manager::cancel)
        plan.items.forEach { manager.notifyIfAllowed(context, it.notificationId, itemNotification(it)) }
        plan.summaryCount?.let { manager.notifyIfAllowed(context, NotificationIds.INCOMING_SUMMARY, countSummary(it)) }
        if (plan.showGroupSummary) manager.notifyIfAllowed(context, NotificationIds.INCOMING_GROUP, groupSummary())
    }

    private fun itemNotification(item: ItemNotification) = baseBuilder()
        .setContentTitle(item.title)
        .setContentText(item.preview)
        .setStyle(NotificationCompat.BigTextStyle().bigText(item.bigText))
        .apply {
            // Files have no copy action; tapping the notification opens the app.
            if (!item.isFile) addAction(0, if (item.isImage) Strings.COPY_IMAGE else Strings.NOTIFICATION_COPY, copyIntent(item))
        }
        .apply {
            item.linkUrl?.takeIf(::isWebLink)?.let { url ->
                addAction(0, Strings.NOTIFICATION_OPEN, openLinkIntent(item.notificationId, url))
            }
        }
        .build()

    private fun countSummary(count: Int) = baseBuilder()
        .setContentTitle(Strings.APP_NAME)
        .setContentText(Strings.newItemsFromLaptop(count))
        .build()

    private fun groupSummary() = baseBuilder()
        .setContentTitle(Strings.APP_NAME)
        .setContentText(Strings.NOTIFICATION_PUBLIC)
        .setGroupSummary(true)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        .build()

    private fun baseBuilder(): NotificationCompat.Builder = NotificationCompat.Builder(context, NotificationChannels.INCOMING)
        .setSmallIcon(R.drawable.ic_notification)
        .setGroup(NotificationIds.GROUP_KEY)
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(publicVersion())
        .setContentIntent(openAppIntent())

    /** Shown on a secure lock screen instead of the content. */
    private fun publicVersion() = NotificationCompat.Builder(context, NotificationChannels.INCOMING)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(Strings.APP_NAME)
        .setContentText(Strings.NOTIFICATION_PUBLIC)
        .build()

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN_APP,
        MainActivity.openTodayIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Copy goes straight to an activity (no service or receiver trampoline, which Android 12+ blocks). */
    private fun copyIntent(item: ItemNotification): PendingIntent = PendingIntent.getActivity(
        context,
        item.notificationId,
        CopyActivity.intent(context, item.itemId, item.notificationId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openLinkIntent(requestCode: Int, url: String): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(Intent.ACTION_VIEW, url.toUri()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val REQUEST_OPEN_APP = 0
    }
}
