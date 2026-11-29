package com.afsh.messages

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.CalendarDate
import com.afsh.messages.helpers.CalendarMonth
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.CalendarSystem.GREGORIAN
import com.afsh.messages.helpers.CalendarSystem.PERSIAN
import com.afsh.messages.helpers.ThreadDates
import com.afsh.messages.helpers.bestDatePattern
import com.afsh.messages.helpers.calendarDate
import com.afsh.messages.helpers.calendarMonthGrid
import com.afsh.messages.helpers.calendarWeekdays
import com.afsh.messages.helpers.firstDayOfWeek
import com.afsh.messages.helpers.formatCalendarHeadline
import com.afsh.messages.helpers.formatDate
import com.afsh.messages.helpers.sameYear
import com.afsh.messages.helpers.withCalendarDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

/** Dates in either calendar and either language: ICU's calendars, so on a device rather than the JVM. */
@RunWith(AndroidJUnit4::class)
class CalendarDateChecks {
    private val now = millis(2026, Calendar.NOVEMBER, 21)
    private val earlierThisYear = millis(2026, Calendar.SEPTEMBER, 21) // 30 Shahrivar 1405
    private val priorYear = millis(2023, Calendar.DECEMBER, 18) // 27 Azar 1402
    private val english = Locale.US
    private val persian = Locale.forLanguageTag("fa")

    private fun millis(year: Int, month: Int, day: Int) = GregorianCalendar(year, month, day, 12, 0).timeInMillis
    private fun list(millis: Long, locale: Locale, calendar: CalendarSystem) =
        formatDate(bestDatePattern(if (sameYear(millis, now, calendar)) "MMMd" else "yyMd", calendar, locale), millis, calendar, locale)

    @Test fun gregorianListDatesKeepTheirLanguage() {
        assertEquals("Sep 21", list(earlierThisYear, english, GREGORIAN))
        assertEquals("12/18/23", list(priorYear, english, GREGORIAN))
        assertEquals("۲۱ سپتامبر", list(earlierThisYear, persian, GREGORIAN))
        assertEquals("۲۳/۱۲/۱۸", list(priorYear, persian, GREGORIAN))
    }

    @Test fun jalaliListDatesInEitherLanguage() {
        assertEquals("۳۰ شهریور", list(earlierThisYear, persian, PERSIAN))
        assertEquals("۰۲/۹/۲۷", list(priorYear, persian, PERSIAN))
        assertEquals("Shahrivar 30", list(earlierThisYear, english, PERSIAN))
        // English names the era of a non-Gregorian year, as ICU does.
        assertEquals("9/27/02 AP", list(priorYear, english, PERSIAN))
    }

    @Test fun dayPillsInEitherCalendar() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(english)
            assertEquals("21 September", ThreadDates.label((earlierThisYear / 1000).toInt(), GREGORIAN, now))
            assertEquals("30 Shahrivar", ThreadDates.label((earlierThisYear / 1000).toInt(), PERSIAN, now))
            assertEquals("27 Azar 1402", ThreadDates.label((priorYear / 1000).toInt(), PERSIAN, now))
            Locale.setDefault(persian)
            assertEquals("۳۰ شهریور", ThreadDates.label((earlierThisYear / 1000).toInt(), PERSIAN, now))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun aJalaliYearTurnsAtNowruz() {
        // Nowruz 1405 fell on 21 March 2026.
        assertTrue(sameYear(millis(2026, Calendar.MARCH, 10), millis(2026, Calendar.MARCH, 25), GREGORIAN))
        assertFalse(sameYear(millis(2026, Calendar.MARCH, 20), millis(2026, Calendar.MARCH, 21), PERSIAN))
        assertTrue(sameYear(millis(2025, Calendar.DECEMBER, 25), millis(2026, Calendar.JANUARY, 5), PERSIAN))
        assertFalse(sameYear(millis(2025, Calendar.DECEMBER, 25), millis(2026, Calendar.JANUARY, 5), GREGORIAN))
    }

    // The phone's language picks the calendar once; after that only the reader does.
    @Test fun thePhoneLanguagePicksTheCalendarOnlyOnTheFirstRun() = IsolatedPreferences("calendar_default_check").use { prefs ->
        prefs.config.applyCalendarDefault("fa")
        assertEquals(PERSIAN, prefs.config.calendarSystem)
        prefs.config.applyCalendarDefault("en")
        assertEquals("A later language change keeps the calendar", PERSIAN, prefs.config.calendarSystem)
        prefs.config.calendarSystem = GREGORIAN
        prefs.config.applyCalendarDefault("fa")
        assertEquals("The reader's choice stays", GREGORIAN, prefs.config.calendarSystem)
        prefs.clear()
        prefs.config.applyCalendarDefault("en")
        assertEquals(GREGORIAN, prefs.config.calendarSystem)
    }

    @Test fun monthGridsFollowJalaliAndGregorianLengthsAndLeapYears() {
        val utc = android.icu.util.TimeZone.getTimeZone("UTC")
        // 1 Farvardin 1405 = Saturday 21 March 2026: 31 days, starts on column 0 (Saturday).
        val farvardin1405 = calendarMonthGrid(CalendarMonth(1405, 0), PERSIAN, persian, utc)
        assertEquals("فروردین ۱۴۰۵", farvardin1405.title)
        assertEquals(31, farvardin1405.days.size)
        assertEquals(0, farvardin1405.leadingEmptyCells)
        assertEquals("۱", farvardin1405.days.first().label)
        assertEquals("۳۱", farvardin1405.days.last().label)
        assertEquals(listOf("ش", "ی", "د", "س", "چ", "پ", "ج"), calendarWeekdays(PERSIAN, persian).map { it.narrow })

        // Jalali in English still starts the week on Saturday, with English weekday/month names and Latin digits.
        val farvardinEn = calendarMonthGrid(CalendarMonth(1405, 0), PERSIAN, english, utc)
        assertEquals("Farvardin 1405", farvardinEn.title)
        assertEquals(android.icu.util.Calendar.SATURDAY, firstDayOfWeek(PERSIAN, english))
        assertEquals("Saturday", calendarWeekdays(PERSIAN, english).first().full)
        assertEquals(0, farvardinEn.leadingEmptyCells)
        assertEquals("1", farvardinEn.days.first().label)

        // Esfand 1403 is a Jalali leap month (30 days); Esfand 1404 has 29 days.
        assertEquals(30, calendarMonthGrid(CalendarMonth(1403, 11), PERSIAN, english, utc).days.size)
        assertEquals(29, calendarMonthGrid(CalendarMonth(1404, 11), PERSIAN, english, utc).days.size)

        // Gregorian February leap vs non-leap, Sunday start in en_US.
        val feb2027 = calendarMonthGrid(CalendarMonth(2027, Calendar.FEBRUARY), GREGORIAN, english, utc)
        val feb2028 = calendarMonthGrid(CalendarMonth(2028, Calendar.FEBRUARY), GREGORIAN, english, utc)
        assertEquals("February 2027", feb2027.title)
        assertEquals(28, feb2027.days.size)
        assertEquals(29, feb2028.days.size)
        assertEquals("Sunday", calendarWeekdays(GREGORIAN, english).first().full)
        // 1 February 2027 is Monday -> 1 leading empty cell after Sunday.
        assertEquals(1, feb2027.leadingEmptyCells)
    }

    @Test fun withCalendarDatePreservesTimeOfDayAcrossShorterMonths() {
        val utc = android.icu.util.TimeZone.getTimeZone("UTC")
        // 31 March 2026 09:45 -> 15 February 2026 09:45 (must not overflow out of February).
        val march31 = android.icu.util.Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.MARCH, 31, 9, 45, 0)
        }.timeInMillis
        val movedGregorian = withCalendarDate(march31, CalendarDate(2026, Calendar.FEBRUARY, 15), GREGORIAN, utc)
        assertEquals(CalendarDate(2026, Calendar.FEBRUARY, 15), calendarDate(movedGregorian, GREGORIAN, utc))
        val check = android.icu.util.Calendar.getInstance(utc).apply { timeInMillis = movedGregorian }
        assertEquals(9, check.get(android.icu.util.Calendar.HOUR_OF_DAY))
        assertEquals(45, check.get(android.icu.util.Calendar.MINUTE))

        // 31 Farvardin 1405 -> 29 Esfand 1405 (keeps 09:45).
        val movedJalali = withCalendarDate(march31, CalendarDate(1405, 11, 29), PERSIAN, utc)
        assertEquals(CalendarDate(1405, 11, 29), calendarDate(movedJalali, PERSIAN, utc))
        val checkJalali = android.icu.util.Calendar.getInstance(utc).apply { timeInMillis = movedJalali }
        assertEquals(9, checkJalali.get(android.icu.util.Calendar.HOUR_OF_DAY))
        assertEquals(45, checkJalali.get(android.icu.util.Calendar.MINUTE))
    }

    @Test fun pickerHeadlineDropsEraAndShowsYearOnlyForOtherYears() {
        val utc = android.icu.util.TimeZone.getTimeZone("UTC")
        val today = CalendarDate(1405, 8, 8) // 8 Azar 1405
        val sameYearDate = CalendarDate(1405, 8, 9) // Sunday 9 Azar 1405
        val nextYearDate = CalendarDate(1406, 0, 1) // Sunday 1 Farvardin 1406
        val sameYearEn = formatCalendarHeadline(sameYearDate, today, PERSIAN, english, utc)
        val nextYearEn = formatCalendarHeadline(nextYearDate, today, PERSIAN, english, utc)
        assertTrue(sameYearEn.contains("Azar"))
        assertFalse(sameYearEn.contains("1405"))
        assertTrue(nextYearEn.contains("1406"))
        assertFalse("English Jalali headline should not show AP era", nextYearEn.contains("AP"))
        val sameYearFa = formatCalendarHeadline(sameYearDate, today, PERSIAN, persian, utc)
        assertTrue(sameYearFa.contains("آذر"))
        assertTrue(sameYearFa.contains("۹"))
    }
}
