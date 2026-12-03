package com.afsh.messages.ui.thread

import org.junit.Assert.assertEquals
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
}
