package com.afsh.messages.receivers

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The incoming SMS reaches Telephony before any lookup that can throw, so a failed contact or
 * filter read never loses the message. Its Room writes and typed event are guarded by
 * tests/check_battery.py and tests/check_messaging_events.py.
 */
class SmsReceiverStoreFirstTest {

    @Test
    fun `sms receive stores the message in Telephony before anything that can fail`() {
        val text = File("src/main/kotlin/com/afsh/messages/receivers/SmsReceiver.kt").readText()
        val insert = text.indexOf("insertNewSMS(")
        assertTrue(insert >= 0)
        listOf("silenceReason(", "getPhotoUriFromPhoneNumber(", "getMyContactsCursor(").forEach { lookup ->
            assertTrue("$lookup must run after insertNewSMS", text.indexOf(lookup) > insert)
        }
    }
}
