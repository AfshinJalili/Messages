package com.afsh.messages.ui.inbox

import com.afsh.messages.models.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * Inbox sections and the multi-select actions. Single one-to-one selections are checked on a device
 * (InboxChecks): their Dial rule needs Android's Patterns.
 */
class InboxStateTest {
    private fun row(
        id: Long,
        title: String = "T$id",
        date: Int = 0,
        read: Boolean = true,
        pinned: Boolean = false,
        muted: Boolean = false,
        group: Boolean = false,
        scheduled: Boolean = false,
    ) = InboxRow(
        conversation = Conversation(
            threadId = id, snippet = "", date = date, read = read, title = title, photoUri = "",
            isGroupConversation = group, phoneNumber = "+15551234567", isScheduled = scheduled,
        ),
        draft = null,
        pinned = pinned,
        muted = muted,
    )

    private fun seconds(calendar: Calendar) = (calendar.timeInMillis / 1000).toInt()

    /** Days are calendar days: the day after a 23-hour daylight-saving day, 24 hours back is two days back. */
    @Test
    fun `sections follow calendar days, across a daylight-saving change too`() {
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        try {
            // Clocks went forward on 8 March 2026 in New York.
            val now = GregorianCalendar(2026, Calendar.MARCH, 9, 0, 30)
            fun at(year: Int, month: Int, day: Int, hour: Int, pinned: Boolean = false, scheduled: Boolean = false) =
                row(1, date = seconds(GregorianCalendar(year, month, day, hour, 0)), pinned = pinned, scheduled = scheduled)

            assertEquals(InboxSection.TODAY, at(2026, Calendar.MARCH, 9, 0).section(now))
            assertEquals(InboxSection.YESTERDAY, at(2026, Calendar.MARCH, 8, 1).section(now))
            assertEquals(InboxSection.YESTERDAY, at(2026, Calendar.MARCH, 8, 23).section(now))
            val dayBefore = row(1, date = seconds(now) - 24 * 3600)
            assertEquals("24 hours back is 7 March here", InboxSection.EARLIER, dayBefore.section(now))
            assertEquals(InboxSection.EARLIER, at(2026, Calendar.FEBRUARY, 28, 12).section(now))
            assertEquals(InboxSection.PINNED, at(2026, Calendar.FEBRUARY, 28, 12, pinned = true).section(now))
            // Across the year end, yesterday is still yesterday.
            assertEquals(InboxSection.YESTERDAY, at(2025, Calendar.DECEMBER, 31, 12).section(GregorianCalendar(2026, Calendar.JANUARY, 1, 9, 0)))
            assertEquals(
                "Future scheduled sends stay in date order without a separate section",
                InboxSection.TODAY,
                at(2026, Calendar.MARCH, 11, 12, scheduled = true).section(now),
            )
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun `a group selection can be renamed`() {
        val group = row(2, "Book club", pinned = true, muted = true, group = true)
        val actions = availableActions(listOf(group), archiveAvailable = true)
        assertTrue(InboxAction.RENAME in actions && InboxAction.DETAILS in actions)
        assertFalse("A group has no single number", InboxAction.DIAL in actions || InboxAction.COPY_NUMBER in actions)
        assertTrue(InboxAction.UNPIN in actions && InboxAction.UNMUTE in actions)
    }

    @Test
    fun `a mixed selection normalizes read, pin and mute state and has no single-thread actions`() {
        val person = row(1, "Mina", read = false)
        val group = row(2, "Book club", pinned = true, muted = true, group = true)
        val both = availableActions(listOf(person, group), archiveAvailable = false)
        assertTrue(InboxAction.ARCHIVE !in both && InboxAction.DETAILS !in both && InboxAction.RENAME !in both && InboxAction.DIAL !in both)
        assertTrue(
            "Mixed read state should allow normalizing the selection in either direction",
            InboxAction.MARK_READ in both && InboxAction.MARK_UNREAD in both,
        )
        // Pin and mute whichever is missing, never offer the inverse.
        assertTrue(InboxAction.PIN in both && InboxAction.UNPIN !in both && InboxAction.MUTE in both && InboxAction.UNMUTE !in both)
    }

    @Test
    fun `the bar ends in Delete and the overflow holds the rest`() {
        val both = availableActions(listOf(row(1, read = false), row(2, pinned = true, muted = true, group = true)), archiveAvailable = true)
        val (bar, overflow) = both.splitForBar()
        assertEquals(InboxAction.DELETE, bar.last())
        assertTrue(bar.size <= PRIMARY_ACTION_COUNT + 1)
        assertEquals(both.toSet(), (bar + overflow).toSet())
        assertTrue(bar.none { it in overflow })
    }

    @Test
    fun `the bar starts with pin, and mute stands in where archive is not offered`() {
        fun bar(archive: Boolean, vararg rows: InboxRow) = availableActions(rows.toList(), archive).splitForBar().first
        val dad = row(1, group = true, read = false)
        assertEquals(
            listOf(InboxAction.PIN, InboxAction.ARCHIVE, InboxAction.MARK_READ, InboxAction.DELETE),
            bar(true, dad),
        )
        assertEquals(
            listOf(InboxAction.UNPIN, InboxAction.MARK_UNREAD, InboxAction.MUTE, InboxAction.DELETE),
            bar(false, row(2, group = true, pinned = true)),
        )
        assertTrue("Some are unread", InboxAction.MARK_READ in bar(true, dad, row(2)))
    }

    @Test
    fun `nothing selected offers nothing`() {
        assertTrue(availableActions(emptyList(), archiveAvailable = true).isEmpty())
    }
}
