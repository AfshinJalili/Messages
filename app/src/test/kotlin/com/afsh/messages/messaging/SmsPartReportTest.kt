package com.afsh.messages.messaging

import org.junit.Assert.assertEquals
import org.junit.Test

private const val SENT = 2
private const val OUTBOX = 4
private const val FAILED = 5

/** The type an SMS row ends with after each of its parts reports, in the order given, starting from [from]. */
private fun afterReports(vararg partsSent: Boolean, from: Int? = OUTBOX): Int =
    partsSent.fold(from) { stored, sent -> smsTypeAfterPartReport(stored, sent) }!!

class SmsPartReportTest {

    @Test
    fun `a one-part message takes its part's outcome`() {
        assertEquals(SENT, afterReports(true))
        assertEquals(FAILED, afterReports(false))
    }

    @Test
    fun `a long message is sent only when every part went`() {
        assertEquals(SENT, afterReports(true, true, true))
    }

    @Test
    fun `a failed part keeps the message failed, whichever part reports last`() {
        assertEquals(FAILED, afterReports(false, true))
        assertEquals(FAILED, afterReports(true, false))
        assertEquals(FAILED, afterReports(true, false, true))
    }

    @Test
    fun `a resend starts from outbox again, so a message that failed before can end sent`() {
        // MessagingUtils.sendSmsMessage writes the reused failed row back as outbox before it sends again.
        assertEquals(SENT, afterReports(true, true, from = OUTBOX))
        // Without that reset the failure would stick.
        assertEquals(FAILED, afterReports(true, true, from = FAILED))
    }

    @Test
    fun `a row that can't be read takes the part's outcome`() {
        assertEquals(SENT, smsTypeAfterPartReport(storedType = null, partSent = true))
        assertEquals(FAILED, smsTypeAfterPartReport(storedType = null, partSent = false))
    }
}
