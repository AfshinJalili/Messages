package com.afsh.messages

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.ScheduleRepeat
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Monthly repeats follow the chosen calendar; ICU's calendars need a device. */
@RunWith(AndroidJUnit4::class)
class ScheduleRepeatChecks {
    private fun at(year: Int, month: Int, day: Int) =
        Calendar.getInstance().apply { clear(); set(year, month - 1, day, 9, 30) }.timeInMillis

    @Test
    fun aMonthIsAMonthOfTheChosenCalendar() {
        val end = at(2027, 1, 31)
        assertEquals(at(2027, 2, 28), ScheduleRepeat.MONTHLY.next(end, end, CalendarSystem.GREGORIAN))
        assertEquals(at(2027, 3, 31), ScheduleRepeat.MONTHLY.next(end, at(2027, 3, 1), CalendarSystem.GREGORIAN))
        // 1 Dey 1405 is 22 December 2026; 1 Bahman is 21 January 2027.
        val firstOfDey = at(2026, 12, 22)
        assertEquals(at(2027, 1, 21), ScheduleRepeat.MONTHLY.next(firstOfDey, firstOfDey, CalendarSystem.PERSIAN))
    }
}
