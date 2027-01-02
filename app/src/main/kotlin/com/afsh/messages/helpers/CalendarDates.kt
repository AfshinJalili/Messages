package com.afsh.messages.helpers

import android.icu.text.DateFormat
import android.icu.text.DateFormatSymbols
import android.icu.text.DateTimePatternGenerator
import android.icu.text.NumberFormat
import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.util.Date
import java.util.Locale

const val MONTHS_PER_YEAR = 12
const val DAYS_PER_WEEK = 7
private const val NOON_HOUR = 12
private val EraPatternTokens = Regex("\\s*G+\\s*")
private val MultipleSpaces = Regex("\\s{2,}")

/**
 * The calendar dates are written in, chosen in Settings independently of the app language: a Persian reader
 * can keep Gregorian dates, and an English reader can use Jalali ones. [icuName] is the ICU calendar keyword.
 */
enum class CalendarSystem(private val icuName: String) {
    GREGORIAN("gregorian"),
    PERSIAN("persian"),
    ;

    /** [locale] with this calendar: month names, numbering and patterns still follow the language. */
    internal fun locale(locale: Locale): ULocale = ULocale.forLocale(locale).setKeywordValue("calendar", icuName)
}

/** A date in a [CalendarSystem]; [month] is 0-based, as in ICU [Calendar.MONTH]. */
data class CalendarDate(val year: Int, val month: Int, val day: Int) : Comparable<CalendarDate> {
    val calendarMonth: CalendarMonth get() = CalendarMonth(year, month)

    override fun compareTo(other: CalendarDate): Int =
        compareValuesBy(this, other, CalendarDate::year, CalendarDate::month, CalendarDate::day)
}

/** A year and 0-based month in a [CalendarSystem] (both Gregorian and Jalali have 12 months). */
data class CalendarMonth(val year: Int, val month: Int) : Comparable<CalendarMonth> {
    /** Stable monotonic key for paging and caching months. */
    val monthKey: Int get() = year * MONTHS_PER_YEAR + month

    override fun compareTo(other: CalendarMonth): Int =
        compareValuesBy(this, other, CalendarMonth::year, CalendarMonth::month)

    /** Months from [this] to [other]; positive when [other] is later. */
    fun monthsUntil(other: CalendarMonth): Int = other.monthKey - monthKey

    /** Shift by [delta] months (positive or negative). */
    fun plusMonths(delta: Int): CalendarMonth {
        val total = monthKey + delta
        return CalendarMonth(Math.floorDiv(total, MONTHS_PER_YEAR), Math.floorMod(total, MONTHS_PER_YEAR))
    }
}

/** One column header of a calendar grid: [narrow] on screen ("S" / "ش") and [full] for TalkBack. */
data class CalendarWeekday(val narrow: String, val full: String)

/** One day in a [CalendarMonthGrid]: its date, localized numeral [label] and full spoken [description]. */
data class CalendarDayCell(
    val date: CalendarDate,
    val label: String,
    val description: String,
)

/** One month ready to render in a 7-column picker grid in [CalendarSystem] and a UI [Locale]. */
data class CalendarMonthGrid(
    val month: CalendarMonth,
    val title: String,
    val leadingEmptyCells: Int,
    val days: List<CalendarDayCell>,
)

/** A fresh install writes dates in the Persian (Jalali) calendar when the phone's own language is Persian. */
fun defaultCalendarSystem(deviceLanguage: String): CalendarSystem =
    if (deviceLanguage == "fa") CalendarSystem.PERSIAN else CalendarSystem.GREGORIAN

private fun dateFormat(pattern: String, calendar: CalendarSystem, locale: Locale = Locale.getDefault()): DateFormat =
    SimpleDateFormat(pattern, calendar.locale(locale))

/** [millis] written with [pattern] in [calendar] ("11 September", "20 Shahrivar", "۲۰ شهریور"). */
fun formatDate(pattern: String, millis: Long, calendar: CalendarSystem, locale: Locale = Locale.getDefault()): String =
    dateFormat(pattern, calendar, locale).format(Date(millis))

/** The locale's own pattern for [skeleton] ("MMMd", "yyMd") in [calendar], whose month and year order can differ. */
fun bestDatePattern(skeleton: String, calendar: CalendarSystem, locale: Locale = Locale.getDefault()): String =
    DateTimePatternGenerator.getInstance(calendar.locale(locale)).getBestPattern(skeleton)

/** Strips ICU era designators (`G`, e.g. "AP" / "ه‍.ش.") from a localized date pattern. */
internal fun stripEraFromPattern(pattern: String): String =
    pattern
        .replace(EraPatternTokens, " ")
        .replace(MultipleSpaces, " ")
        .trim()
        .trimEnd(',', '،')

/** Short localized date with year and no era suffix ("Dec 2, 2026", "Azar 11, 1405", "۱۱ آذر ۱۴۰۵"). */
fun formatShortDateWithYear(
    millis: Long,
    calendar: CalendarSystem,
    locale: Locale = Locale.getDefault(),
): String = formatDate(stripEraFromPattern(bestDatePattern("yMMMd", calendar, locale)), millis, calendar, locale)

private fun yearCalendar(calendar: CalendarSystem): Calendar = Calendar.getInstance(calendar.locale(Locale.ROOT))

private fun Calendar.sameYear(a: Long, b: Long): Boolean {
    timeInMillis = a
    val era = get(Calendar.ERA)
    val year = get(Calendar.YEAR)
    timeInMillis = b
    return get(Calendar.ERA) == era && get(Calendar.YEAR) == year
}

/** Whether [a] and [b] fall in the same year of [calendar]: a Jalali year turns at Nowruz, not on 1 January. */
fun sameYear(a: Long, b: Long, calendar: CalendarSystem): Boolean = yearCalendar(calendar).sameYear(a, b)

/**
 * The pattern of an inbox or search list date: month and day this year ([sameYear]), else a numeric date. Jalali
 * dates are written one way in either language, as the rest of the app does ("1 Dey", "1402/6/24"): what ICU picks
 * for them changes with the Android version, and puts the month first ("دی ۱") on Android 13.
 */
fun listDatePattern(sameYear: Boolean, calendar: CalendarSystem, locale: Locale): String = when (calendar) {
    CalendarSystem.PERSIAN -> if (sameYear) "d MMM" else "yyyy/M/d"
    CalendarSystem.GREGORIAN -> bestDatePattern(if (sameYear) "MMMd" else "yyMd", calendar, locale)
}

/** Thread-safe per-thread ICU formatter for inbox/search list dates; see [listDatePattern]. */
class CalendarListFormatter(private val calendar: CalendarSystem, private val locale: Locale) {
    private val sameYearPattern = listDatePattern(sameYear = true, calendar, locale)
    private val priorYearPattern = listDatePattern(sameYear = false, calendar, locale)
    private val perThread = object : ThreadLocal<State>() {
        override fun initialValue() = newState(TimeZone.getDefault().id)
    }

    private fun newState(zoneId: String) = State(
        zoneId = zoneId,
        yearCal = yearCalendar(calendar),
        sameYearFormat = dateFormat(sameYearPattern, calendar, locale),
        priorYearFormat = dateFormat(priorYearPattern, calendar, locale),
    )

    private class State(
        val zoneId: String,
        val yearCal: Calendar,
        val sameYearFormat: DateFormat,
        val priorYearFormat: DateFormat,
    )

    fun format(millis: Long, nowMillis: Long): String {
        val currentZone = TimeZone.getDefault().id
        var state = perThread.get()
        if (state == null || state.zoneId != currentZone) {
            state = newState(currentZone)
            perThread.set(state)
        }
        val formatter = if (state.yearCal.sameYear(millis, nowMillis)) state.sameYearFormat else state.priorYearFormat
        return formatter.format(Date(millis))
    }
}

private fun calendarInstance(
    calendar: CalendarSystem,
    locale: Locale = Locale.ROOT,
    timeZone: TimeZone = TimeZone.getDefault(),
): Calendar = Calendar.getInstance(timeZone, calendar.locale(locale))

/** [millis] broken into year, 0-based month and day of month in [calendar]. */
fun calendarDate(
    millis: Long,
    calendar: CalendarSystem,
    timeZone: TimeZone = TimeZone.getDefault(),
): CalendarDate = calendarInstance(calendar, timeZone = timeZone).run {
    timeInMillis = millis
    CalendarDate(get(Calendar.YEAR), get(Calendar.MONTH), get(Calendar.DAY_OF_MONTH))
}

/** Local noon on [CalendarDate] in [calendar]: stays inside the day across midnight DST transitions. */
fun CalendarDate.atNoonMillis(
    calendar: CalendarSystem,
    timeZone: TimeZone = TimeZone.getDefault(),
): Long = calendarInstance(calendar, timeZone = timeZone).apply {
    clear()
    set(year, month, day, NOON_HOUR, 0, 0)
}.timeInMillis

/** [millis] moved to [date] in [calendar], keeping its local time of day. */
fun withCalendarDate(
    millis: Long,
    date: CalendarDate,
    calendar: CalendarSystem,
    timeZone: TimeZone = TimeZone.getDefault(),
): Long = calendarInstance(calendar, timeZone = timeZone).apply {
    timeInMillis = millis
    val hour = get(Calendar.HOUR_OF_DAY)
    val minute = get(Calendar.MINUTE)
    val second = get(Calendar.SECOND)
    val ms = get(Calendar.MILLISECOND)
    clear()
    set(date.year, date.month, date.day, hour, minute, second)
    set(Calendar.MILLISECOND, ms)
}.timeInMillis

/** Localized digits for a day or year number without grouping separators ("1405" or "۱۴۰۵"). */
fun formatCalendarNumber(
    value: Int,
    calendar: CalendarSystem,
    locale: Locale = Locale.getDefault(),
): String = NumberFormat.getIntegerInstance(calendar.locale(locale)).apply {
    isGroupingUsed = false
}.format(value)

/** Month and year title for [month] in [calendar] ("Azar 1405", "آذر ۱۴۰۵", "November 2026"). */
fun formatCalendarMonthTitle(
    month: CalendarMonth,
    calendar: CalendarSystem,
    locale: Locale = Locale.getDefault(),
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val uLocale = calendar.locale(locale)
    val cal = Calendar.getInstance(timeZone, uLocale).apply {
        clear()
        set(month.year, month.month, 1, NOON_HOUR, 0, 0)
    }
    return SimpleDateFormat("LLLL yyyy", uLocale).apply { this.timeZone = timeZone }.format(cal.time)
}

/** Selected-date headline in [calendar]: "Sun 29 Nov" this year, with the year otherwise. */
fun formatCalendarHeadline(
    date: CalendarDate,
    today: CalendarDate,
    calendar: CalendarSystem,
    locale: Locale = Locale.getDefault(),
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val pattern = if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy"
    val formatter = dateFormat(pattern, calendar, locale).apply { this.timeZone = timeZone }
    return formatter.format(Date(date.atNoonMillis(calendar, timeZone)))
}

/** First day of the week: Saturday for Jalali regardless of UI language; locale-defined for Gregorian. */
fun firstDayOfWeek(calendar: CalendarSystem, locale: Locale = Locale.getDefault()): Int =
    if (calendar == CalendarSystem.PERSIAN) Calendar.SATURDAY else calendarInstance(calendar, locale).firstDayOfWeek

/** Seven localized weekday column headers starting at [firstDayOfWeek] for [calendar] and [locale]. */
fun calendarWeekdays(
    calendar: CalendarSystem,
    locale: Locale = Locale.getDefault(),
): List<CalendarWeekday> {
    val weekStart = firstDayOfWeek(calendar, locale)
    val symbols = DateFormatSymbols.getInstance(calendar.locale(locale))
    val narrow = symbols.getWeekdays(DateFormatSymbols.STANDALONE, DateFormatSymbols.NARROW)
    val wide = symbols.getWeekdays(DateFormatSymbols.STANDALONE, DateFormatSymbols.WIDE)
    return List(DAYS_PER_WEEK) { offset ->
        val dow = ((weekStart - 1 + offset) % DAYS_PER_WEEK) + 1
        CalendarWeekday(narrow[dow], wide[dow])
    }
}

/** Build one month's grid of localized title and day cells in [calendar]. */
fun calendarMonthGrid(
    month: CalendarMonth,
    calendar: CalendarSystem,
    locale: Locale = Locale.getDefault(),
    timeZone: TimeZone = TimeZone.getDefault(),
): CalendarMonthGrid {
    val uLocale = calendar.locale(locale)
    val cal = Calendar.getInstance(timeZone, uLocale)
    val weekStart = firstDayOfWeek(calendar, locale)

    cal.clear()
    cal.set(month.year, month.month, 1, NOON_HOUR, 0, 0)
    val firstDow = cal.get(Calendar.DAY_OF_WEEK)
    val leadingEmptyCells = ((firstDow - weekStart) + DAYS_PER_WEEK) % DAYS_PER_WEEK
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val titleFormat = SimpleDateFormat("LLLL yyyy", uLocale).apply { this.timeZone = timeZone }
    val title = titleFormat.format(cal.time)
    val descriptionFormat = SimpleDateFormat("EEEE d MMMM yyyy", uLocale).apply { this.timeZone = timeZone }
    val numberFormat = NumberFormat.getIntegerInstance(uLocale).apply { isGroupingUsed = false }

    val days = List(daysInMonth) { index ->
        val day = index + 1
        cal.set(Calendar.DAY_OF_MONTH, day)
        CalendarDayCell(
            date = CalendarDate(month.year, month.month, day),
            label = numberFormat.format(day),
            description = descriptionFormat.format(cal.time),
        )
    }

    return CalendarMonthGrid(
        month = month,
        title = title,
        leadingEmptyCells = leadingEmptyCells,
        days = days,
    )
}
