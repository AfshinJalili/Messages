package com.afsh.messages.helpers

import com.afsh.messages.extensions.config
import com.afsh.messages.receivers.PreferencesContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarDatesTest {
    @Test
    fun `a Persian phone starts in the Jalali calendar and any other in the Gregorian`() {
        assertEquals(CalendarSystem.PERSIAN, defaultCalendarSystem("fa"))
        assertEquals(CalendarSystem.GREGORIAN, defaultCalendarSystem("en"))
        assertEquals(CalendarSystem.GREGORIAN, defaultCalendarSystem("ar"))
    }

    // The phone's language picks the calendar once; after that only the reader does.
    @Test
    fun `the phone language picks the calendar only on the first run`() {
        val context = PreferencesContext()
        val config = context.config
        config.applyCalendarDefault("fa")
        assertEquals(CalendarSystem.PERSIAN, config.calendarSystem)
        config.applyCalendarDefault("en")
        assertEquals("A later language change keeps the calendar", CalendarSystem.PERSIAN, config.calendarSystem)
        config.calendarSystem = CalendarSystem.GREGORIAN
        config.applyCalendarDefault("fa")
        assertEquals("The reader's choice stays", CalendarSystem.GREGORIAN, config.calendarSystem)
        context.preferences.values.clear()
        config.applyCalendarDefault("en")
        assertEquals(CalendarSystem.GREGORIAN, config.calendarSystem)
    }

    @Test
    fun `calendar months shift cleanly across year boundaries`() {
        val esfand = CalendarMonth(1405, 11)
        assertEquals(CalendarMonth(1406, 0), esfand.plusMonths(1))
        assertEquals(CalendarMonth(1405, 10), esfand.plusMonths(-1))
        assertEquals(CalendarMonth(1404, 11), esfand.plusMonths(-12))
        assertEquals(13, CalendarMonth(1405, 0).monthsUntil(CalendarMonth(1406, 1)))
        assertEquals(-1, CalendarMonth(1406, 0).monthsUntil(esfand))
    }

    @Test
    fun `calendar dates order by year then month then day`() {
        assertTrue(CalendarDate(1405, 8, 9) < CalendarDate(1405, 8, 10))
        assertTrue(CalendarDate(1405, 8, 30) < CalendarDate(1405, 9, 1))
        assertTrue(CalendarDate(1405, 11, 29) < CalendarDate(1406, 0, 1))
        assertEquals(CalendarMonth(1405, 8), CalendarDate(1405, 8, 9).calendarMonth)
    }

    @Test
    fun `era tokens are stripped from ICU date patterns`() {
        assertEquals("MMM d, y", stripEraFromPattern("MMM d, y G"))
        assertEquals("d MMM y", stripEraFromPattern("d MMM y G"))
        assertEquals("y MMM d", stripEraFromPattern("G y MMM d"))
        assertEquals("MMM d, y", stripEraFromPattern("MMM d, y"))
    }
}
