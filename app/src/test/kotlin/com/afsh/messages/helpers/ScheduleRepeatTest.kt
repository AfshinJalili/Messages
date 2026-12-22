package com.afsh.messages.helpers

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleRepeatTest {
    private fun at(year: Int, month: Int, day: Int, hour: Int = 9) =
        Calendar.getInstance().apply { clear(); set(year, month - 1, day, hour, 30) }.timeInMillis

    @Test
    fun `the next time keeps the hour and is after now`() {
        val start = at(2026, 12, 22)
        assertNull(ScheduleRepeat.NEVER.next(start, start, CalendarSystem.GREGORIAN))
        assertEquals(at(2026, 12, 23), ScheduleRepeat.DAILY.next(start, start, CalendarSystem.GREGORIAN))
        assertEquals(at(2026, 12, 29), ScheduleRepeat.WEEKLY.next(start, start, CalendarSystem.GREGORIAN))
        // The phone was off for ten days: it goes on from now, not once for each day missed.
        assertEquals(
            at(2027, 1, 2),
            ScheduleRepeat.DAILY.next(start, at(2027, 1, 1, hour = 12), CalendarSystem.GREGORIAN),
        )
    }

    @Test
    fun `a mute ends by itself`() {
        val now = at(2026, 12, 22, hour = 22)
        assertEquals(at(2026, 12, 22, hour = 23), MuteDuration.HOUR.until(now))
        assertEquals(at(2026, 12, 23, hour = 6), MuteDuration.EIGHT_HOURS.until(now))
        assertEquals(at(2026, 12, 23, hour = 8) - 30 * 60_000, MuteDuration.TOMORROW.until(now))
        assertNull(MuteDuration.ALWAYS.until(now))
    }

    @Test
    fun `folders take conversations in and out`() {
        val folders = emptyList<InboxFolder>().withNew(" کار ", setOf(1)).withNew("خانواده", emptySet())
        assertEquals(listOf("کار", "خانواده"), folders.map { it.name })
        assertEquals(setOf(1L, 2L), folders.toggled(1, setOf(1, 2)).first().threads)
        assertEquals(emptySet<Long>(), folders.toggled(1, setOf(1)).first().threads)
        assertEquals("شرکت", folders.renamed(1, "شرکت").first().name)
    }
}
