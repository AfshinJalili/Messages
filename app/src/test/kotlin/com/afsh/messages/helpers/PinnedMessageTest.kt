package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PinnedMessageTest {
    private fun pin(date: Int) = PinnedMessage(
        threadId = 1,
        messageId = date.toLong(),
        isMms = false,
        text = "p$date",
        date = date,
    )
    private val pins = listOf(pin(100), pin(200), pin(300))

    @Test
    fun `the banner shows the nearest pin above, never one further down`() {
        assertEquals("At the newest messages, the newest pin", 300, pins.nearestAbove(900..950)?.date)
        assertEquals(200, pins.nearestAbove(250..280)?.date)
        assertEquals(100, pins.nearestAbove(150..190)?.date)
        assertNull("Every pin is below", pins.nearestAbove(10..50))
    }

    @Test
    fun `a pin on screen keeps the one above it, or itself when it is the first`() {
        assertEquals(100, pins.nearestAbove(150..250)?.date)
        assertEquals(100, pins.nearestAbove(50..250)?.date)
        assertNull(emptyList<PinnedMessage>().nearestAbove(0..500))
    }

    @Test
    fun `an SMS and an MMS with one id are two pins`() {
        assertEquals(false, pin(100).isSameMessage(pin(100).copy(isMms = true)))
        assertEquals(true, pin(100).isSameMessage(pin(100).copy(text = "edited", date = 5)))
    }
}
