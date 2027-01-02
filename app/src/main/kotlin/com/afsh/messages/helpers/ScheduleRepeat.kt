package com.afsh.messages.helpers

import androidx.annotation.StringRes
import com.afsh.messages.R
import java.util.Calendar
import kotlinx.serialization.Serializable

/** How often a scheduled message goes again after it was sent. */
enum class ScheduleRepeat(@StringRes val label: Int) {
    NEVER(R.string.repeat_never),
    DAILY(R.string.repeat_daily),
    WEEKLY(R.string.repeat_weekly),
    MONTHLY(R.string.repeat_monthly),
    ;

    /**
     * The first time after [now] that keeps [millis]'s time of day, or null for [NEVER]. A month is a month of
     * [calendar]: the 1st of each Jalali month for someone who reads Jalali dates. The 31st falls back to a
     * shorter month's last day without moving later months off the 31st.
     */
    fun next(millis: Long, now: Long, calendar: CalendarSystem): Long? {
        if (this == NEVER || millis <= 0L) return null
        // Counted from [millis] each time, so a short month or a clock change does not shift the ones after it.
        val approxStep = when {
            millis > now -> 1
            this == DAILY -> ((now - millis) / MILLIS_PER_DAY).coerceAtLeast(1L).toInt().coerceAtLeast(1)
            this == WEEKLY -> ((now - millis) / (MILLIS_PER_DAY * DAYS_PER_WEEK))
                .coerceAtLeast(1L).toInt().coerceAtLeast(1)
            else -> {
                val startMonth = calendarDate(millis, calendar).calendarMonth
                val nowMonth = calendarDate(now, calendar).calendarMonth
                startMonth.monthsUntil(nowMonth).coerceAtLeast(1)
            }
        }
        return generateSequence(maxOf(1, approxStep - 1)) { it + 1 }.map { step ->
            when (this) {
                DAILY -> plusDays(millis, step)
                WEEKLY -> plusDays(millis, step * DAYS_PER_WEEK)
                else -> plusMonths(millis, step, calendar)
            }
        }.first { it > now }
    }

    private fun plusDays(millis: Long, days: Int): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis

    private fun plusMonths(millis: Long, months: Int, calendar: CalendarSystem): Long {
        val date = calendarDate(millis, calendar)
        val month = date.calendarMonth.plusMonths(months)
        // The last day of a month is the day before the next one starts.
        val following = month.plusMonths(1).let { CalendarDate(it.year, it.month, 1) }.atNoonMillis(calendar)
        val lastDay = calendarDate(plusDays(following, -1), calendar).day
        return withCalendarDate(millis, CalendarDate(month.year, month.month, minOf(date.day, lastDay)), calendar)
    }
}

private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

@Serializable
private data class StoredRepeat(val messageId: Long, val repeat: ScheduleRepeat)

private const val SCHEDULE_REPEATS = "schedule_repeats"

fun Config.repeatOf(messageId: Long): ScheduleRepeat =
    storedList(SCHEDULE_REPEATS, StoredRepeat.serializer()).firstOrNull { it.messageId == messageId }?.repeat
        ?: ScheduleRepeat.NEVER

fun Config.setRepeat(messageId: Long, repeat: ScheduleRepeat) {
    val others = storedList(SCHEDULE_REPEATS, StoredRepeat.serializer()).filterNot { it.messageId == messageId }
    val list = if (repeat == ScheduleRepeat.NEVER) others else others + StoredRepeat(messageId, repeat)
    storeList(SCHEDULE_REPEATS, StoredRepeat.serializer(), list)
}

/** Every repeating message's rhythm, by message id. */
fun Config.repeats(): Map<Long, ScheduleRepeat> =
    storedList(SCHEDULE_REPEATS, StoredRepeat.serializer()).associate { it.messageId to it.repeat }
