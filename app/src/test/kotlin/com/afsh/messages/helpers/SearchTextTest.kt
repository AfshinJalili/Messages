package com.afsh.messages.helpers

import com.afsh.messages.search.SearchCorpus
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextTest {
    @Test
    fun `any part of any text finds that text, and its ranges are in order`() {
        val random = Random(7)
        val alphabet = "aZ é É ß İ ı 0۵٥ یيىکك أإآة ۀ \u200c\u200f\u0640\u064E\u0301 -%_\\*.[( " +
            "日本が 한국 ف👨\u200d👩❤\uFE0F\u2067\n\t"
        repeat(40_000) {
            val text = String(CharArray(1 + random.nextInt(30)) { alphabet[random.nextInt(alphabet.length)] })
            val from = random.nextInt(text.length)
            val part = text.substring(from, from + 1 + random.nextInt(text.length - from))
            val query = SearchQuery(part)
            val ranges = query.ranges(text)
            assertEquals("$text / $part", !query.isBlank, query.matches(text))
            assertEquals("$text / $part", query.matches(text), ranges.isNotEmpty())
            assertTrue(ranges.all { it.first >= 0 && it.last < text.length && !it.isEmpty() })
            assertTrue(ranges.zipWithNext().all { (a, b) -> a.last < b.first })
            // What is highlighted is itself a match.
            ranges.forEach { assertTrue("$text / $part / $it", query.matches(text.substring(it))) }
        }
    }

    @Test
    fun `random other words are not found`() {
        val random = Random(8)
        fun word(letters: String) = String(CharArray(3 + random.nextInt(5)) { letters[random.nextInt(letters.length)] })
        repeat(20_000) {
            // The two halves of each alphabet share no letter under any folding.
            val text = "${word("abcdeABCDEé")} ${word("ابپتثجآ")} ${word("01234۰۱۲۳۴")}"
            assertFalse(text, SearchQuery(word("fghijFGHIJ")).matches(text))
            assertFalse(text, SearchQuery(word("یکگلمنيك")).matches(text))
            assertFalse(text, SearchQuery(word("56789۵۶۷۸۹")).matches(text))
        }
    }

    @Test
    fun `a blank query, or one of invisible marks alone, matches nothing`() {
        listOf("", "   ", "\u200c", "\u200f", "\u0640").forEach {
            assertTrue(SearchQuery(it).isBlank)
            assertFalse(SearchQuery(it).matches("hello \u200c سلام"))
        }
    }

    @Test
    fun `a contact shows once per number, unless its conversation does already`() {
        val contacts = listOf(
            ContactNumber("Sara Work", "02188000000", ""),
            ContactNumber("sara", "+989121234567", ""),
            ContactNumber("SARA", "0912 123 9999", ""),
            ContactNumber("SARA", "+989121239999", ""),
            ContactNumber("Mina", "+989350000000", ""),
        )
        fun found(query: String, shown: List<String> = emptyList()) =
            contactsWithoutConversation(contacts, shown, SearchQuery(query)).map { it.number }
        assertEquals(listOf("+989121234567", "0912 123 9999", "02188000000"), found("Sara"))
        assertEquals(listOf("0912 123 9999", "02188000000"), found("Sara", shown = listOf("09121234567", "MyBank")))
        assertEquals(listOf("+989350000000"), found("0935"))
        assertEquals(emptyList<String>(), found("nobody"))
    }

    @Test
    fun `a common word stops early, and asking for more goes on from the same order`() {
        val mail = SearchCorpus.mailbox(20_000).mail
        val shown = FakeIndex(mail) { _, _ -> true }
        val search = MessageSearch(shown, FakeIndex(emptyList()) { _, _ -> true }) { emptySet() }
        val first = search.find(SearchQuery("a"), limit = 100)
        assertEquals(100, first.hits.size)
        assertTrue(first.more)
        assertTrue("read ${shown.textsRead} of ${mail.size} texts for one page", shown.textsRead <= 1_000)
        val second = search.find(SearchQuery("a"), limit = 200)
        assertEquals(first.hits.map { it.ref.key }, second.hits.take(100).map { it.ref.key })
        val all = search.find(SearchQuery("a"), limit = Int.MAX_VALUE)
        assertFalse(all.more)
        assertFalse("exactly at the limit there is no more", search.find(SearchQuery("a"), limit = all.hits.size).more)
        assertEquals(all.hits.map { it.ref.date }.sortedDescending(), all.hits.map { it.ref.date })
        assertEquals(all.hits.size, all.hits.distinctBy { it.ref.key }.size)
    }

    @Test
    fun `media can be asked for alone`() {
        val search = SearchSubject().searchOf(*SearchCorpus.mailbox(2_000).mail.toTypedArray())
        assertEquals(1, search.find(SearchQuery("quokka"), 10, MessageKind.WITH_PHOTO).hits.size)
        assertEquals(2, search.find(SearchQuery("quokka"), 10, MessageKind.WITH_MEDIA).hits.size)
        assertEquals(2, search.find(SearchQuery(""), 10, MessageKind.WITH_PHOTO).hits.size)
    }

    @Test
    fun `when the phone's store fails, the cache still answers and says so`() {
        val mail = SearchCorpus.mailbox(2_000).mail
        val broken = object : MessageIndex {
            override fun refs(threadId: Long?): List<MessageRef> = error("no access")
            override fun texts(refs: List<MessageRef>): List<SearchableMessage> = error("no access")
            override fun messages(refs: List<MessageRef>) = error("no access")
        }
        val cache = FakeIndex(mail.filter { it.cached && !it.recycled }) { _, one -> !one.spam }
        val found = MessageSearch(cache, broken) { emptySet() }.find(SearchQuery("zanzibar"), limit = 100)
        assertEquals(1, found.hits.size)
        assertTrue(found.historyFailed)
    }

    @Test
    fun `a search nobody waits for stops`() {
        class Stopped : RuntimeException()
        val index = FakeIndex(SearchCorpus.mailbox(20_000).mail) { _, _ -> true }
        val search = MessageSearch(index, FakeIndex(emptyList()) { _, _ -> true }) { emptySet() }
        var checks = 0
        val stopped = runCatching { search.find(SearchQuery("xylophone"), 100) { if (++checks == 5) throw Stopped() } }
        assertTrue(stopped.exceptionOrNull() is Stopped)
        assertTrue(index.textsRead <= 2_000)
    }
}
