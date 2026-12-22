package com.afsh.messages.ui.components

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.afsh.commons.extensions.getTimeFormat
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.CalendarDate
import com.afsh.messages.helpers.CalendarListFormatter
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.ThreadDates
import com.afsh.messages.helpers.calendarDate
import com.afsh.messages.helpers.formatDate
import com.afsh.messages.helpers.sameYear
import com.afsh.messages.helpers.withCalendarDate
import java.util.Calendar
import java.util.Locale

enum class RelativeDay { TODAY, YESTERDAY, EARLIER }

/** The calendar chosen in Settings; composables enter `CalendarDates` through this file rather than `config`. */
fun appCalendar(context: Context): CalendarSystem = context.config.calendarSystem

/** Active UI locale from [context], keeping scoped locale overrides aligned with `stringResource`. */
fun appLocale(context: Context): Locale = context.resources.configuration.locales[0] ?: Locale.getDefault()

fun relativeDay(millis: Long, now: Calendar = Calendar.getInstance()): RelativeDay {
    val day = Calendar.getInstance().apply { timeInMillis = millis }
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun Calendar.sameDay(other: Calendar) =
        get(Calendar.YEAR) == other.get(Calendar.YEAR) && get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        day.sameDay(now) -> RelativeDay.TODAY
        day.sameDay(yesterday) -> RelativeDay.YESTERDAY
        else -> RelativeDay.EARLIER
    }
}

/** [millis] written with a date [pattern] ("EEE d MMM") in the calendar chosen in Settings. */
fun dateText(context: Context, pattern: String, millis: Long): String =
    formatDate(pattern, millis, appCalendar(context), appLocale(context))

/** [millis] broken into a [CalendarDate] in the calendar chosen in Settings. */
fun appCalendarDate(context: Context, millis: Long): CalendarDate = calendarDate(millis, appCalendar(context))

/** [millis] moved to [date] in the calendar chosen in Settings, keeping its local time of day. */
fun withAppCalendarDate(context: Context, millis: Long, date: CalendarDate): Long =
    withCalendarDate(millis, date, appCalendar(context))

/** A conversation's day pill in the app's calendar and UI locale. */
fun threadDayLabel(context: Context, seconds: Int): String =
    ThreadDates.label(seconds, appCalendar(context), locale = appLocale(context))

/** "18 Sep", with the year when it is not this year, in the app's calendar. */
fun shortDate(context: Context, millis: Long, now: Calendar = Calendar.getInstance()): String {
    val calendar = appCalendar(context)
    return formatDate(if (sameYear(millis, now.timeInMillis, calendar)) "d MMM" else "d MMM yyyy", millis, calendar, appLocale(context))
}

private data class ListTimestampFormatKey(
    val localeTag: String,
    val yesterdayLabel: String,
    val calendar: CalendarSystem,
)

/**
 * Inbox, Archive and Search row timestamps: clock time today, Yesterday, then a compact date via
 * [CalendarListFormatter]. Per-thread calendars avoid allocating on every list row.
 */
private class CachedListTimestampFormatter(val key: ListTimestampFormatKey, locale: Locale) {
    private val dates = CalendarListFormatter(key.calendar, locale)
    private val perThread = object : ThreadLocal<PerThreadState>() {
        override fun initialValue() = PerThreadState(
            dayCal = Calendar.getInstance(),
            yesterdayCal = Calendar.getInstance(),
        )
    }

    private class PerThreadState(
        val dayCal: Calendar,
        val yesterdayCal: Calendar,
    )

    fun format(context: Context, millis: Long, now: Calendar?): String {
        val state = perThread.get()!!
        val ref = now ?: state.yesterdayCal.apply { timeInMillis = System.currentTimeMillis() }
        val refYear = ref.get(Calendar.YEAR)
        val refDayOfYear = ref.get(Calendar.DAY_OF_YEAR)
        val day = state.dayCal.apply { timeInMillis = millis }
        val dayYear = day.get(Calendar.YEAR)
        val dayOfYear = day.get(Calendar.DAY_OF_YEAR)
        if (dayYear == refYear && dayOfYear == refDayOfYear) {
            return DateFormat.format(context.getTimeFormat(), millis).toString()
        }
        // Compute yesterday without cloning `now` on every row.
        val prevDay = if (refDayOfYear > 1) {
            dayYear == refYear && dayOfYear == refDayOfYear - 1
        } else {
            val yest = state.yesterdayCal
            yest.timeInMillis = ref.timeInMillis
            yest.add(Calendar.DAY_OF_YEAR, -1)
            dayYear == yest.get(Calendar.YEAR) && dayOfYear == yest.get(Calendar.DAY_OF_YEAR)
        }
        if (prevDay) return key.yesterdayLabel
        return dates.format(millis, ref.timeInMillis)
    }
}

@Volatile
private var cachedListTimestampFormatter: CachedListTimestampFormatter? = null

/** Conversation and search list timestamps. Keeps the app's 12/24-hour time setting for today. */
fun conversationListTimestamp(
    context: Context,
    millis: Long,
    now: Calendar? = null,
): String {
    val locale = appLocale(context)
    val key = ListTimestampFormatKey(locale.toLanguageTag(), context.getString(R.string.inbox_section_yesterday), appCalendar(context))
    var formatter = cachedListTimestampFormatter
    if (formatter == null || formatter.key != key) {
        formatter = CachedListTimestampFormatter(key, locale)
        cachedListTimestampFormatter = formatter
    }
    return formatter.format(context, millis, now)
}

/** Today, Yesterday, or [shortDate]. */
fun dayLabel(context: Context, millis: Long, now: Calendar = Calendar.getInstance()): String =
    when (relativeDay(millis, now)) {
        RelativeDay.TODAY -> context.getString(R.string.inbox_section_today)
        RelativeDay.YESTERDAY -> context.getString(R.string.inbox_section_yesterday)
        RelativeDay.EARLIER -> shortDate(context, millis, now)
    }

/** "Today · 12:41", "18 Sep · 09:12": the day and the time in the app's 12 or 24 hour setting. */
@Composable
fun rememberDayAndTime(millis: Long): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val calendar = appCalendar(context)
    return remember(millis, calendar, configuration) { dayAndTime(context, millis) }
}

/** [rememberDayAndTime] outside a composition. */
fun dayAndTime(context: Context, millis: Long): String =
    context.getString(
        R.string.day_and_time,
        dayLabel(context, millis),
        DateFormat.format(context.getTimeFormat(), millis).toString(),
    )

/** For send times: Today, Tomorrow, or "Fri 25 Sep" (with the year when it is not this year). */
fun upcomingDayLabel(context: Context, millis: Long, now: Calendar = Calendar.getInstance()): String {
    val day = Calendar.getInstance().apply { timeInMillis = millis }
    val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
    fun Calendar.sameDay(other: Calendar) =
        get(Calendar.YEAR) == other.get(Calendar.YEAR) && get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        day.sameDay(now) -> context.getString(R.string.inbox_section_today)
        day.sameDay(tomorrow) -> context.getString(R.string.day_tomorrow)
        else -> {
            val calendar = appCalendar(context)
            formatDate(
                if (sameYear(millis, now.timeInMillis, calendar)) "EEE d MMM" else "EEE d MMM yyyy",
                millis,
                calendar,
                appLocale(context),
            )
        }
    }
}

/** "Tomorrow · 09:00": a send time in the app's 12 or 24 hour setting. */
fun upcomingDayAndTime(context: Context, millis: Long): String =
    context.getString(R.string.day_and_time, upcomingDayLabel(context, millis), DateFormat.format(context.getTimeFormat(), millis).toString())
