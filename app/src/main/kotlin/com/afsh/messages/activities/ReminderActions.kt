package com.afsh.messages.activities

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.lifecycle.lifecycleScope
import com.afsh.messages.R
import com.afsh.messages.helpers.Reminder
import com.afsh.messages.helpers.ReminderTime
import com.afsh.messages.helpers.Reminders
import com.afsh.messages.models.Message
import com.afsh.messages.ui.components.Choice
import com.afsh.messages.ui.components.choose
import com.afsh.messages.ui.components.upcomingDayAndTime
import com.afsh.messages.ui.schedule.ScheduleTarget
import kotlinx.coroutines.launch

/** When to bring [message] of the conversation called [title] up again. */
internal fun ThreadActivity.askReminder(message: Message, title: String) {
    val now = System.currentTimeMillis()
    val times = ReminderTime.entries
        .map { it to it.millis(now) }
        .filter { (time, millis) -> millis != null || time == ReminderTime.OTHER }
    choose(
        title = getString(R.string.remind_me),
        choices = times.map { (time, millis) ->
            Choice(time to millis, getString(time.label), millis?.let { upcomingDayAndTime(this, it) })
        },
    ) { (_, millis) ->
        if (millis != null) {
            setReminder(message, title, millis)
        } else {
            reminderFor = message to title
            pickReminderTime.launch(SendLaterActivity.Request(ScheduleTarget("", "")))
        }
    }
}

internal fun ThreadActivity.setReminder(message: Message, title: String, millis: Long) {
    val id = message.getStableId().hashCode()
    val reminders = Reminders(this)
    reminders.add(Reminder(id, message.threadId, message.id, message.isMMS, title, message.body, millis))
    lifecycleScope.launch {
        val result = snackbarHost.showSnackbar(
            message = getString(R.string.reminder_set, upcomingDayAndTime(this@setReminder, millis)),
            actionLabel = getString(com.afsh.commons.R.string.undo),
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) reminders.remove(id)
    }
}
