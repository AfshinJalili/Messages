package com.afsh.messages.helpers

import android.icu.text.DateFormat
import android.icu.text.DateTimePatternGenerator
import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.icu.util.ULocale
import java.util.Date
import java.util.Locale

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

/** A fresh install writes dates in the Persian (Jalali) calendar when the phone's own language is Persian. */
fun defaultCalendarSystem(deviceLanguage: String): CalendarSystem =
    if (deviceLanguage == "fa") CalendarSystem.PERSIAN else CalendarSystem.GREGORIAN

/**
 * A formatter for an ICU [pattern] ("d MMMM", "EEE d MMM yyyy") in [calendar]: "11 September" or "20 Shahrivar",
 * "۲۰ شهریور". Time fields format as in any calendar. ICU formatters are not thread-safe: keep one per thread.
 */
fun dateFormat(pattern: String, calendar: CalendarSystem, locale: Locale = Locale.getDefault()): DateFormat =
    SimpleDateFormat(pattern, calendar.locale(locale))

/** [millis] written with [pattern] in [calendar]; see [dateFormat]. */
fun formatDate(pattern: String, millis: Long, calendar: CalendarSystem, locale: Locale = Locale.getDefault()): String =
    dateFormat(pattern, calendar, locale).format(Date(millis))

/** The locale's own pattern for [skeleton] ("MMMd", "yyMd") in [calendar], whose month and year order can differ. */
fun bestDatePattern(skeleton: String, calendar: CalendarSystem, locale: Locale = Locale.getDefault()): String =
    DateTimePatternGenerator.getInstance(calendar.locale(locale)).getBestPattern(skeleton)

/** A calendar of [calendar] for [sameYear]; reuse it on one thread when comparing many dates. */
fun yearCalendar(calendar: CalendarSystem): Calendar = Calendar.getInstance(calendar.locale(Locale.ROOT))

/** Whether [a] and [b] fall in the same year of this calendar: a Jalali year turns at Nowruz, not on 1 January. */
fun Calendar.sameYear(a: Long, b: Long): Boolean {
    timeInMillis = a
    val era = get(Calendar.ERA)
    val year = get(Calendar.YEAR)
    timeInMillis = b
    return get(Calendar.ERA) == era && get(Calendar.YEAR) == year
}

/** [Calendar.sameYear] in [calendar]. */
fun sameYear(a: Long, b: Long, calendar: CalendarSystem): Boolean = yearCalendar(calendar).sameYear(a, b)
