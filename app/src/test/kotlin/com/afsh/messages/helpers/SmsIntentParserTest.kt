package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Recipients of the sms/mms URIs that compose intents and "respond via message" carry, from the scheme and the
 * decoded scheme-specific part the entry points read off the Uri.
 */
class SmsIntentParserTest {
    private fun recipients(scheme: String?, part: String?) = SmsIntentParser.recipients(scheme, part)?.toList()

    @Test
    fun `every sms and mms scheme gives the bare number`() {
        listOf("sms", "smsto", "mms", "mmsto").forEach { scheme ->
            // Telecom encodes the plus sign of a quick-reply uri; the decoded part has it back.
            assertEquals(scheme, listOf("+989121234567"), recipients(scheme, "+989121234567"))
            assertEquals(scheme, listOf("09121234567"), recipients(scheme, "09121234567"))
        }
    }

    @Test
    fun `separators split recipients and the query is not part of them`() {
        assertEquals(listOf("123", "456"), recipients("smsto", "123;456"))
        assertEquals(listOf("123", "456"), recipients("mmsto", "123,456"))
        assertEquals(listOf("123"), recipients("sms", "123?body=hi"))
    }

    @Test
    fun `another scheme, or none, has no recipients`() {
        assertNull(recipients("tel", "123"))
        assertNull(recipients(null, "123"))
        assertNull(recipients("sms", null))
    }
}
