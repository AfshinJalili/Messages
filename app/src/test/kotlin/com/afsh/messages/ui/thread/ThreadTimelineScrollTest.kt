package com.afsh.messages.ui.thread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThreadTimelineScrollTest {
    @Test
    fun `reversed scroll shift places the unread divider with context above it`() {
        assertEquals(
            690,
            reversedScrollShift(
                viewportStart = 0,
                viewportEnd = 1000,
                itemOffset = 0,
                itemSize = 60,
                topFraction = UNREAD_TOP_FRACTION,
            ),
        )
        assertEquals(
            0,
            reversedScrollShift(
                viewportStart = 0,
                viewportEnd = 1000,
                itemOffset = 840,
                itemSize = 60,
                topFraction = UNREAD_TOP_FRACTION,
            ),
        )
        assertEquals(
            880,
            reversedScrollShift(viewportStart = 0, viewportEnd = 1000, itemOffset = 0, itemSize = 120),
        )
        assertEquals(
            450,
            reversedScrollShift(viewportStart = 0, viewportEnd = 1000, itemOffset = 0, itemSize = 100, centre = true),
        )
        assertEquals(
            0,
            reversedScrollShift(viewportStart = 0, viewportEnd = 0, itemOffset = 0, itemSize = 60),
        )
    }

    @Test
    fun `reversed scroll shift centres search matches inside messages taller than the viewport`() {
        // Long message (3000px) in a 1000px viewport, initially pinned at bottom (itemOffset = 0).
        // Match near top (5%): scrolls up toward older text (-2350 -> scrollBy(+2350f)).
        assertEquals(
            -2350,
            reversedScrollShift(
                viewportStart = 0,
                viewportEnd = 1000,
                itemOffset = 0,
                itemSize = 3000,
                centre = true,
                matchFraction = 0.05f,
            ),
        )
        // Match in middle (50%): centres the midpoint (-1000 -> scrollBy(+1000f)).
        assertEquals(
            -1000,
            reversedScrollShift(
                viewportStart = 0,
                viewportEnd = 1000,
                itemOffset = 0,
                itemSize = 3000,
                centre = true,
                matchFraction = 0.5f,
            ),
        )
        // Match near bottom (95%): lifts the bottom of the bubble into the viewport centre (+350).
        assertEquals(
            350,
            reversedScrollShift(
                viewportStart = 0,
                viewportEnd = 1000,
                itemOffset = 0,
                itemSize = 3000,
                centre = true,
                matchFraction = 0.95f,
            ),
        )
    }

    @Test
    fun `searchMatchFraction computes relative match position`() {
        assertEquals(0.375f, searchMatchFraction("aaBBcccc", "bb")!!, 0.01f)
        assertNull(searchMatchFraction("hello", "missing"))
        assertNull(searchMatchFraction("hello", "   "))
    }
}
