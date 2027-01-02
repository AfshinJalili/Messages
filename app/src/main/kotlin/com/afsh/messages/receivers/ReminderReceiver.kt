package com.afsh.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.Reminders
import com.afsh.messages.helpers.playMessageSound
import com.afsh.messages.helpers.showReminder

/** A reminder's time has come: brings its message up again. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = goAsyncInBackground {
        val reminder = Reminders(context).take(intent.getIntExtra(Reminders.REMINDER_ID, 0))
            ?: return@goAsyncInBackground
        if (ChatLock.from(context).isLocked(reminder.threadId)) {
            // Nothing of a locked chat goes to the tray: it is heard, and being unread again brings its dot.
            if (!context.config.isConversationMuted(reminder.threadId)) {
                context.playMessageSound(reminder.threadId)
            }
            ConversationRepository.from(context).markThreadUnread(reminder.threadId)
        } else {
            context.showReminder(reminder)
        }
    }
}
