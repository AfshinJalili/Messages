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
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.bestDatePattern
import com.afsh.messages.helpers.dateFormat
import com.afsh.messages.helpers.formatDate
import com.afsh.messages.helpers.sameYear
import com.afsh.messages.helpers.yearCalendar
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class RelativeDay { TODAY, YESTERDAY, EARLIER }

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
fun dateText(context: Context, pattern: String, millis: Long): String = formatDate(pattern, millis, context.config.calendarSystem)

/** "18 Sep", with the year when it is not this year, in the app's calendar. */
fun shortDate(context: Context, millis: Long, now: Calendar = Calendar.getInstance()): String {
    val calendar = context.config.calendarSystem
    return formatDate(if (sameYear(millis, now.timeInMillis, calendar)) "d MMM" else "d MMM yyyy", millis, calendar)
}

private data class ListTimestampFormatKey(
    val localeTag: String,
    val yesterdayLabel: String,
    val calendar: CalendarSystem,
)

/**
 * Inbox, Archive and Search row timestamps: clock time today, Yesterday, then a compact date: the locale's
 * month and day this year (skeleton MMMd), numeric for older years (yyMd). Formatters are kept per thread,
 * since a list formats every row.
 */
private class CachedListTimestampFormatter(val key: ListTimestampFormatKey, locale: Locale) {
    private val sameYearPattern = bestDatePattern("MMMd", key.calendar, locale)
    private val priorYearPattern = bestDatePattern("yyMd", key.calendar, locale)
    private val perThread = object : ThreadLocal<PerThreadState>() {
        override fun initialValue() = PerThreadState(
            dayCal = Calendar.getInstance(),
            yesterdayCal = Calendar.getInstance(),
            yearCal = yearCalendar(key.calendar),
            sameYearFormat = dateFormat(sameYearPattern, key.calendar, locale),
            priorYearFormat = dateFormat(priorYearPattern, key.calendar, locale),
        )
    }

    private class PerThreadState(
        val dayCal: Calendar,
        val yesterdayCal: Calendar,
        val yearCal: android.icu.util.Calendar,
        val sameYearFormat: android.icu.text.DateFormat,
        val priorYearFormat: android.icu.text.DateFormat,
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
        val format = if (state.yearCal.sameYear(millis, ref.timeInMillis)) state.sameYearFormat else state.priorYearFormat
        return format.format(Date(millis))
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
    val locale = context.resources.configuration.locales[0]
    val key = ListTimestampFormatKey(locale.toLanguageTag(), context.getString(R.string.inbox_section_yesterday), context.config.calendarSystem)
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
    return remember(millis, configuration) {
        val time = DateFormat.format(context.getTimeFormat(), millis).toString()
        context.getString(R.string.day_and_time, dayLabel(context, millis), time)
    }
}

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
            val calendar = context.config.calendarSystem
            formatDate(if (sameYear(millis, now.timeInMillis, calendar)) "EEE d MMM" else "EEE d MMM yyyy", millis, calendar)
        }
    }
}

/** "Tomorrow · 09:00": a send time in the app's 12 or 24 hour setting. */
fun upcomingDayAndTime(context: Context, millis: Long): String =
    context.getString(R.string.day_and_time, upcomingDayLabel(context, millis), DateFormat.format(context.getTimeFormat(), millis).toString())
