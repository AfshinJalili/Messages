package com.afsh.messages.helpers

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.afsh.commons.extensions.notificationManager
import com.afsh.messages.R
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.extensions.config

private const val REMINDER_TAG = "reminder"

/** [reminder]'s message, brought up again. A tap opens it in its conversation. */
fun Context.showReminder(reminder: Reminder) {
    if (config.isConversationMuted(reminder.threadId)) return
    val channelId = messageChannelId(reminder.threadId)
    val lockScreenVisibility = config.lockScreenVisibilitySetting
    val showsSender = lockScreenShowsSender(lockScreenVisibility)
    val showsMessage = lockScreenShowsMessage(lockScreenVisibility)
    val redactedTitle = if (showsSender) reminder.title else getString(R.string.app_launcher_name)
    val redactedText = getString(R.string.reminder)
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
    val publicVersion = NotificationCompat.Builder(this, channelId)
        .setContentTitle(redactedTitle)
        .setContentText(redactedText)
        .setColor(primaryRoleColor())
        .setSmallIcon(R.drawable.ic_message_bubble)
        .setCategory(Notification.CATEGORY_REMINDER)
        .build()
    val notification = NotificationCompat.Builder(this, channelId)
        .setContentTitle(redactedTitle)
        .setContentText(if (showsMessage) reminder.text else redactedText)
        .setSubText(getString(R.string.reminder))
        .setColor(primaryRoleColor())
        .setSmallIcon(R.drawable.ic_message_bubble)
        .setContentIntent(open)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(publicVersion)
        .setAutoCancel(true)
        .apply {
            if (showsMessage) setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
        }
    notificationManager.notify(REMINDER_TAG, reminder.id, notification.build())
}
