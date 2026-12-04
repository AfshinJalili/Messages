package com.afsh.messages.helpers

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
