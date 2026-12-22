package com.afsh.messages.ui.search

import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What search shows for a query: which matches each filter keeps, and the excerpt of a long match. */
class SearchStateTest {
    private fun result(id: Long, title: String, snippet: String, threadId: Long = id) =
        SearchResult(id, title, snippet, "fixture date", threadId, "")

    @Test
    fun `filters separate people, messages and media, and the entry media filter is photos only`() {
        val person = SearchMatch(result(CONVERSATION_SEARCH_RESULT_ID, "Fixture person", "fixture-address", threadId = 9_001))
        val textMessage = SearchMatch(result(9_002, "Fixture text", "synthetic body"))
        val photo = SearchMatch(result(9_003, "Fixture photo", "photo name"), media = true, photo = true)
        val video = SearchMatch(result(9_004, "Fixture video", "video name"), media = true)
        val matches = listOf(person, textMessage, photo, video)

        assertEquals(listOf(person), SearchUiState(query = "fixture", filter = SearchFilter.PEOPLE, matches = matches).visibleMatches)
        assertEquals(
            listOf(textMessage, photo, video),
            SearchUiState(query = "fixture", filter = SearchFilter.MESSAGES, matches = matches).visibleMatches,
        )
        assertEquals(listOf(photo, video), SearchUiState(query = "fixture", filter = SearchFilter.MEDIA, matches = matches).visibleMatches)
        assertEquals(listOf(photo), SearchUiState(filter = SearchFilter.MEDIA, matches = matches).visibleMatches)
    }

    @Test
    fun `contacts without a conversation stay few among all results, and people are all in People`() {
        val contacts = List(20) {
            SearchMatch(result(CONVERSATION_SEARCH_RESULT_ID, "Fixture $it", "$it", 0).copy(contactNumber = "$it"))
        }
        val message = SearchMatch(result(9_005, "Fixture text", "synthetic body"))
        val state = SearchUiState(query = "fixture", matches = contacts + message, more = true)
        assertEquals(contacts.take(5) + message, state.visibleMatches)
        assertEquals(contacts, state.copy(filter = SearchFilter.PEOPLE).visibleMatches)
        assertTrue(state.canLoadMore)
        assertFalse(state.copy(filter = SearchFilter.PEOPLE).canLoadMore)
        assertEquals(21, (contacts + message).distinctBy { it.key }.size)
    }

    @Test
    fun `another filter searches again unless every result is already here`() {
        val done = SearchUiState(query = "fixture")
        assertFalse(done.filterNeedsSearch)
        assertTrue(done.copy(more = true).filterNeedsSearch)
        assertTrue(done.copy(mediaOnly = true).filterNeedsSearch)
        assertTrue(done.copy(loading = true).filterNeedsSearch)
        assertTrue(done.copy(query = "").filterNeedsSearch)
    }

    @Test
    fun `an excerpt starts near a match written another way`() {
        val snippet = "متن ".repeat(20) + "كتاب ۱۲۳" + " متن".repeat(20)
        assertEquals("…" + snippet.substring(80 - 40), searchExcerpt(snippet, "کتاب 123"))
    }

    @Test
    fun `a conversation shows its first message and counts the rest until it is unfolded`() {
        val chatty = List(3) { SearchMatch(result(9_101L + it, "Fixture chatty", "needle", threadId = 9_100)) }
        val quiet = SearchMatch(result(9_201, "Fixture quiet", "needle"))
        val messages = listOf(chatty[0], quiet, chatty[1], chatty[2])

        assertEquals(listOf(SearchRow(chatty[0], hidden = 2), SearchRow(quiet)), foldMessages(messages, emptySet()))
        assertEquals((chatty + quiet).map { SearchRow(it) }, foldMessages(messages, setOf(9_100L)))
    }

    @Test
    fun `a long excerpt keeps context before the literal match`() {
        val snippet = "before ".repeat(12) + "Needle" + " after".repeat(12)
        val matchIndex = snippet.indexOf("Needle")
        assertEquals("…" + snippet.substring(matchIndex - 40), searchExcerpt(snippet, " needle "))
        assertEquals("needle begins here", searchExcerpt("needle begins here", "needle"))
    }
}
