package com.afsh.messages.helpers

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.afsh.commons.extensions.notificationManager
import com.afsh.messages.R
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.extensions.notificationHelper

private const val REMINDER_TAG = "reminder"

/** [reminder]'s message, brought up again. A tap opens it in its conversation; [hidden] tells nothing about it. */
fun Context.showReminder(reminder: Reminder, hidden: Boolean) {
    notificationHelper.createDefaultChannel()
    val intent = Intent(this, ThreadActivity::class.java)
        .putExtra(THREAD_ID, reminder.threadId)
        .putExtra(THREAD_TITLE, reminder.title)
        .putExtra(SEARCHED_MESSAGE_ID, reminder.messageId)
        .putExtra(SEARCHED_MESSAGE_IS_MMS, reminder.isMms)
    val open = PendingIntent.getActivity(
        this,
        reminder.id,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
        .setContentTitle(if (hidden) getString(R.string.app_launcher_name) else reminder.title)
        .setContentText(if (hidden) getString(R.string.reminder) else reminder.text)
        .setSubText(getString(R.string.reminder))
        .setColor(primaryRoleColor())
        .setSmallIcon(R.drawable.ic_message_bubble)
        .setContentIntent(open)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
    if (!hidden) notification.setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
    notificationManager.notify(REMINDER_TAG, reminder.id, notification.build())
}
