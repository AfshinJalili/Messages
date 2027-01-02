package com.afsh.messages.helpers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.util.Log
import com.afsh.commons.extensions.notificationManager
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.notificationHelper

private const val TAG = "MessageSound"

/** The sound now playing; without a reference it could be collected, and stop, before it ends. */
@Volatile
private var playing: Ringtone? = null

/** The channel [threadId]'s notifications go to: its own when it has custom notifications, else the shared one. */
internal fun Context.messageChannelId(threadId: Long): String {
    if (threadId.toString() in config.customNotifications) return threadId.toString()
    notificationHelper.createDefaultChannel()
    return NOTIFICATION_CHANNEL_ID
}

/**
 * Plays what a notification of [threadId] would sound like, for a chat that may not post one. Silent whenever that
 * notification would be: its channel or the app's notifications are off, Do Not Disturb is on, or the phone's
 * ringer is off (which [Ringtone] checks itself, from the channel's audio attributes).
 */
internal fun Context.playMessageSound(threadId: Long) {
    val channel = notificationManager.getNotificationChannel(messageChannelId(threadId)) ?: return
    if (!notificationManager.sounds(channel)) return
    runCatching { playing?.stop() }
    playing = runCatching {
        RingtoneManager.getRingtone(this, channel.sound)?.apply {
            channel.audioAttributes?.let { audioAttributes = it }
            play()
        }
    }.onFailure {
        Log.w(TAG, "Failed to play message sound for thread $threadId", it)
    }.getOrNull()
}

private fun NotificationManager.sounds(channel: NotificationChannel): Boolean {
    val disturbs = currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL || channel.canBypassDnd()
    val audible = channel.sound != null && channel.importance >= NotificationManager.IMPORTANCE_DEFAULT
    return areNotificationsEnabled() && audible && disturbs
}
