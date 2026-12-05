package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Test

/** DeletionChecks shortens the undo window on the device, so the shipped length is held here. */
class UndoDurationTest {
    @Test
    fun `a deletion can be undone for five seconds`() {
        assertEquals(5_000, SWIPE_UNDO_DURATION_MS)
    }
}
