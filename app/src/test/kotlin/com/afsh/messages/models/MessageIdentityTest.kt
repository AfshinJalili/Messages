package com.afsh.messages.models

import com.afsh.messages.ui.thread.message
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SMS and MMS ids come from separate provider tables and can collide; list identity keeps them apart. */
class MessageIdentityTest {
    @Test
    fun `an SMS and an MMS with the same id are different items`() {
        val sms = message(7)
        assertFalse(Message.areItemsTheSame(sms, sms.copy(isMMS = true)))
        assertTrue(Message.areItemsTheSame(sms, sms.copy(body = "edited")))
    }

    /** Moved from ThreadDateChecks: a bubble's footer redraws when its delivery status, SIM or type changes. */
    @Test
    fun `status, SIM and type changes refresh the footer`() {
        val sent = message(1, type = 2)
        assertFalse(Message.areContentsTheSame(sent, sent.copy(status = 64)))
        assertFalse(Message.areContentsTheSame(sent, sent.copy(subscriptionId = 2)))
        assertFalse(Message.areContentsTheSame(sent, sent.copy(type = 5)))
        assertTrue(Message.areContentsTheSame(sent, sent.copy()))
    }
}
