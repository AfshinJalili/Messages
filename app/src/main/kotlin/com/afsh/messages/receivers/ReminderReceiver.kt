package com.afsh.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.afsh.messages.extensions.notificationHelper
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.Reminders

/** A reminder's time has come: brings its message up again. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = goAsyncInBackground {
        val reminder = Reminders(context).take(intent.getIntExtra(Reminders.REMINDER_ID, 0)) ?: return@goAsyncInBackground
        context.notificationHelper.showReminder(reminder, hidden = ChatLock.from(context).isLocked(reminder.threadId))
    }
}
