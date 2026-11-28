package com.afsh.messages

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.CalendarSystem.GREGORIAN
import com.afsh.messages.helpers.CalendarSystem.PERSIAN
import com.afsh.messages.helpers.ThreadDates
import com.afsh.messages.helpers.bestDatePattern
import com.afsh.messages.helpers.formatDate
import com.afsh.messages.helpers.sameYear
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
}
