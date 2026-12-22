package com.afsh.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.afsh.messages.extensions.rescheduleAllScheduledMessages
import com.afsh.messages.helpers.Reminders

/**
 * Reschedules alarms after boot/package updates.
 */
class RescheduleAlarmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        goAsyncInBackground {
            context.rescheduleAllScheduledMessages()
            Reminders(context).reschedule()
        }
    }
}
