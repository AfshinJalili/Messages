package com.afsh.messages.ui.thread

import com.afsh.messages.models.ThreadItem.ThreadDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which day the floating pill names and how far the next day's pill pushes it, from the rows on screen. */
class ThreadStickyDateTest {
    // Newest first: index 0 is the bottom of the list, and each day's row sits above (after) its messages.
    private val items = listOf(message(5), message(4), ThreadDateTime(200), message(3), message(2), ThreadDateTime(100), message(1))

    // Pill 24 px inside a 48 px day row; the slot rests 8 px below the top, so a 24 px pill ends at 32 and keeps 8 more clear.
    private val slot = 8
    private val padding = 12
    private fun day(top: Int) = VisibleRow(2, top, 48)
    private fun sticky(vararg rows: VisibleRow) = stickyDay(items, rows.toList(), slot, padding)

    @Test
    fun `names the day of the topmost row while its own row is above the screen`() {
        assertEquals(StickyDay(date = 100, dayIndex = 5, covers = false, push = 0), sticky(VisibleRow(3, -50, 100), day(50), VisibleRow(1, 98, 100)))
    }

    @Test
    fun `the next day's pill pushes the sticky pill up`() {
        assertEquals(-8, sticky(VisibleRow(3, -80, 100), day(20))?.push)
    }

    @Test
    fun `a day row takes over exactly as the pill it pushed leaves the slot`() {
        // One pixel before the handover, the outgoing pill's last pixel row is still on screen: 8 - 31 + 24 = 1.
        assertEquals(StickyDay(date = 100, dayIndex = 5, covers = false, push = -31), sticky(VisibleRow(3, -103, 100), day(-3)))
        assertEquals(StickyDay(date = 200, dayIndex = 2, covers = true, push = 0), sticky(VisibleRow(3, -104, 100), day(-4)))
        assertEquals(StickyDay(date = 200, dayIndex = 2, covers = true, push = 0), sticky(day(-40), VisibleRow(1, 8, 100)))
    }

    @Test
    fun `nothing when no row is visible or no day starts at or above the slot`() {
        assertNull(sticky())
        assertNull(sticky(VisibleRow(6, -50, 100)))
        assertNull(sticky(VisibleRow(6, -50, 100), VisibleRow(5, 50, 48)))
    }
}
