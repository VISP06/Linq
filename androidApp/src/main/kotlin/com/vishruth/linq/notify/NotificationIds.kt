package com.vishruth.linq.notify

/** Fixed notification ids. Item notifications use `NotificationPlanner.notificationIdFor`, which starts at 1000. */
object NotificationIds {
    const val SYNC_SERVICE = 1
    const val INCOMING_SUMMARY = 2
    const val INCOMING_GROUP = 3
    const val GROUP_KEY = "com.vishruth.linq.INCOMING"
}
