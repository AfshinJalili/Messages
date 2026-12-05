package com.afsh.messages.receivers

import com.afsh.messages.receivers.DeleteSmsReceiver.Companion.messagesToDelete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeleteSmsReceiverTest {

    @Test
    fun `an SMS and an MMS with the same id are each deleted from their own table`() {
        assertEquals(
            listOf(7L to false, 7L to true, 8L to false),
            messagesToDelete(longArrayOf(7, 7, 8), booleanArrayOf(false, true, false)),
        )
    }

    @Test
    fun `lists that do not pair up delete nothing`() {
        assertNull(messagesToDelete(longArrayOf(7, 8), booleanArrayOf(false)))
        assertNull(messagesToDelete(longArrayOf(7), booleanArrayOf(false, true)))
    }

    @Test
    fun `a missing list deletes nothing`() {
        assertNull(messagesToDelete(null, booleanArrayOf(false)))
        assertNull(messagesToDelete(longArrayOf(7), null))
    }
}
