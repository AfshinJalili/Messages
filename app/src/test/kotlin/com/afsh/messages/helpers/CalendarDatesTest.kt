package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarDatesTest {
    @Test
    fun `a Persian phone starts in the Jalali calendar and any other in the Gregorian`() {
        assertEquals(CalendarSystem.PERSIAN, defaultCalendarSystem("fa"))
        assertEquals(CalendarSystem.GREGORIAN, defaultCalendarSystem("en"))
        assertEquals(CalendarSystem.GREGORIAN, defaultCalendarSystem("ar"))
    }
}
