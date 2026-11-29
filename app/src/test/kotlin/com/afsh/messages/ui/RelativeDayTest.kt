package com.afsh.messages.ui

import com.afsh.messages.ui.components.RelativeDay
import com.afsh.messages.ui.components.relativeDay
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

/** Today and Yesterday buckets. Date text runs through ICU calendars, so it is checked on a device (CalendarDateChecks). */
class RelativeDayTest {

    private val now = GregorianCalendar(2026, Calendar.NOVEMBER, 21, 16, 0, 0)
    private val today = GregorianCalendar(2026, Calendar.NOVEMBER, 21, 9, 15, 0).timeInMillis
    private val yesterday = GregorianCalendar(2026, Calendar.NOVEMBER, 20, 18, 0, 0).timeInMillis
    private val earlierThisYear = GregorianCalendar(2026, Calendar.SEPTEMBER, 21, 15, 30, 0).timeInMillis
    private val priorYear = GregorianCalendar(2023, Calendar.DECEMBER, 18, 10, 0, 0).timeInMillis

    @Test
    fun relativeDayBuckets() {
        assertEquals(RelativeDay.TODAY, relativeDay(today, now))
        assertEquals(RelativeDay.YESTERDAY, relativeDay(yesterday, now))
        assertEquals(RelativeDay.EARLIER, relativeDay(earlierThisYear, now))
        assertEquals(RelativeDay.EARLIER, relativeDay(priorYear, now))
    }
}
