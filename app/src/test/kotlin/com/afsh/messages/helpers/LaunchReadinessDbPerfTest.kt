package com.afsh.messages.helpers

import com.afsh.messages.extensions.config
import com.afsh.messages.models.MmsAddress
import com.afsh.messages.receivers.PreferencesContext
import com.google.android.mms.pdu_alt.PduHeaders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

class LaunchReadinessDbPerfTest {

    @Test
    fun `forEachJsonArrayElement streams objects including escaped quotes and braces`() {
        val input = "\uFEFF  [ {\"a\":\"hello \\\"}\\\" world\"}, {\"b\": {\"nested\": [1, 2]}} ]  "
        val items = ArrayList<String>()
        forEachJsonArrayElement(StringReader(input)) { items += it }
        assertEquals(
            listOf("{\"a\":\"hello \\\"}\\\" world\"}", "{\"b\": {\"nested\": [1, 2]}}"),
            items,
        )
    }

    @Test
    fun `forEachJsonArrayElement handles empty array and rejects malformed inputs`() {
        val empty = ArrayList<String>()
        forEachJsonArrayElement(StringReader(" [ ] ")) { empty += it }
        assertTrue(empty.isEmpty())

        assertThrows(InvalidBackupException::class.java) { forEachJsonArrayElement(StringReader("{}")) {} }
        assertThrows(InvalidBackupException::class.java) { forEachJsonArrayElement(StringReader("[{\"a\":1}")) {} }
        assertThrows(InvalidBackupException::class.java) { forEachJsonArrayElement(StringReader("[1]")) {} }
        assertThrows(InvalidBackupException::class.java) { forEachJsonArrayElement(StringReader("[] trailing")) {} }
    }

    @Test
    fun `mmsThreadAddresses keeps group participants and avoids polluting 1-to-1 inbox threads`() {
        val group = listOf(
            MmsAddress("insert-address-token", PduHeaders.FROM, 106),
            MmsAddress("+989120000001", PduHeaders.FROM, 106),
            MmsAddress("+989120000002", PduHeaders.TO, 106),
            MmsAddress("+989120000003", PduHeaders.CC, 106),
        )
        assertEquals(
            setOf("+989120000001", "+989120000002", "+989120000003"),
            mmsThreadAddresses(messageBox = 1, addresses = group),
        )

        val oneToOneInbox = listOf(
            MmsAddress("+989120000001", PduHeaders.FROM, 106),
            MmsAddress("+989120000099", PduHeaders.TO, 106),
        )
        assertEquals(setOf("+989120000001"), mmsThreadAddresses(messageBox = 1, addresses = oneToOneInbox))

        val oneToOneSent = listOf(
            MmsAddress("insert-address-token", PduHeaders.FROM, 106),
            MmsAddress("+989120000002", PduHeaders.TO, 106),
        )
        assertEquals(setOf("+989120000002"), mmsThreadAddresses(messageBox = 2, addresses = oneToOneSent))
    }

    @Test
    fun `generateRandomId produces positive distinct ids within expected digit bounds`() {
        val ids = (1..200).map { generateRandomId() }
        assertTrue(ids.all { it in 100_000_000L..999_999_999L })
        assertTrue("Expected distinct ids across tight loop", ids.toSet().size > 195)
        assertTrue(generateRandomId(18) > 0L)
    }

    @Test
    fun `parseBankSms does not crash on huge comma-grouped amounts`() {
        val body = "برداشت 1,000,000,000,000,000,000,000 تومان از حساب 1234567890"
        assertNull(parseBankSms(body))
    }

    @Test
    fun `search history sanitizes newlines and skips malformed thread ids`() {
        val context = PreferencesContext()
        val config = context.config
        config.addRecentSearch("hello\nworld")
        assertEquals(listOf("hello world"), config.recentSearches)

        context.preferences.values[OPENED_SEARCH_RESULTS] = "not-a-number hello\n7 hello\n7 hello"
        assertEquals(mapOf(7L to 2), config.openedFromSearch("hello"))

        config.addOpenedSearchResult("foo\nbar", 9L)
        assertEquals(mapOf(9L to 1), config.openedFromSearch("foo bar"))
    }
}
