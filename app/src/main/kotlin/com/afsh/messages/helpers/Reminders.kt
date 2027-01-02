package com.afsh.messages.helpers

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.AlarmManagerCompat
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.receivers.ReminderReceiver
import java.util.Calendar
import kotlinx.serialization.Serializable

private const val REMINDERS = "message_reminders"
private const val EVENING_HOUR = 20
private const val MORNING_HOUR = 9

/** A message to be brought up again at [millis]. */
@Serializable
data class Reminder(
    val id: Int,
    val threadId: Long,
    val messageId: Long,
    val isMms: Boolean,
    val title: String,
    val text: String,
    val millis: Long,
)

/** The times offered for a reminder; [OTHER] picks any other. */
enum class ReminderTime(@StringRes val label: Int) {
    HOUR(R.string.remind_hour),
    EVENING(R.string.remind_evening),
    MORNING(R.string.remind_morning),
    OTHER(R.string.remind_other),
    ;

    /** When that is, or null when it has passed today ([EVENING]) or is for the person to pick ([OTHER]). */
    fun millis(now: Long): Long? = Calendar.getInstance().run {
        timeInMillis = now
        if (this@ReminderTime == HOUR) {
            add(Calendar.HOUR_OF_DAY, 1)
            return timeInMillis
        }
        if (this@ReminderTime == MORNING) add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, if (this@ReminderTime == EVENING) EVENING_HOUR else MORNING_HOUR)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        timeInMillis.takeIf { this@ReminderTime != OTHER && it > now }
    }
}

/** Keeps the reminders and their alarms. A reminder is gone once it was shown. */
class Reminders(private val context: Context) {
    private val config = context.config
    private var list: List<Reminder>
        get() = config.storedList(REMINDERS, Reminder.serializer())
        set(value) = config.storeList(REMINDERS, Reminder.serializer(), value)

    fun add(reminder: Reminder) = synchronized(mutationLock) {
        list = list.filterNot { it.id == reminder.id } + reminder
        setAlarm(reminder)
    }

    fun remove(id: Int) = synchronized(mutationLock) {
        list = list.filterNot { it.id == id }
        cancelAlarm(id)
    }

    /** The reminder whose alarm fired; it is not kept any longer. */
    fun take(id: Int): Reminder? = synchronized(mutationLock) {
        list.firstOrNull { it.id == id }?.also { list = list - it }
    }

    /** Alarms do not outlive a restart or an update. */
    fun reschedule() = synchronized(mutationLock) {
        list.forEach(::setAlarm)
    }

    /** Within minutes is close enough for a reminder, so it needs no exact-alarm permission. */
    private fun setAlarm(reminder: Reminder) = AlarmManagerCompat.setAndAllowWhileIdle(
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager,
        AlarmManager.RTC_WAKEUP,
        reminder.millis,
        alarm(reminder.id, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
    )

    private fun cancelAlarm(id: Int) {
        alarmOrNull(id)?.cancel()
    }

    private fun alarm(id: Int, flags: Int) = PendingIntent.getBroadcast(
        context,
        id,
        Intent(context, ReminderReceiver::class.java).putExtra(REMINDER_ID, id),
        flags,
    )

    private fun alarmOrNull(id: Int): PendingIntent? = PendingIntent.getBroadcast(
        context,
        id,
        Intent(context, ReminderReceiver::class.java).putExtra(REMINDER_ID, id),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val REMINDER_ID = "reminder_id"
        private val mutationLock = Any()
    }
}
