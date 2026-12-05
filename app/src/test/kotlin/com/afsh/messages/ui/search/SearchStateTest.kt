package com.afsh.messages.ui.search

import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import org.junit.Assert.assertEquals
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
    fun `a long excerpt keeps context before the literal match`() {
        val snippet = "before ".repeat(12) + "Needle" + " after".repeat(12)
        val matchIndex = snippet.indexOf("Needle")
        assertEquals("…" + snippet.substring(matchIndex - 40), searchExcerpt(snippet, " needle "))
        assertEquals("needle begins here", searchExcerpt("needle begins here", "needle"))
    }
}
