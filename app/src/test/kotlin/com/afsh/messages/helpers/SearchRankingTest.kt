package com.afsh.messages.helpers

import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who and what search shows first, over synthetic people and messages. */
class SearchRankingTest {
    private class Sender(val name: String, val tie: SearchTie, val daysAgo: Double)

    private val father = Sender("بابا جون", SearchTie(personal = true, sent = 30), daysAgo = 3.0)
    // Saved in the contacts like everyone else, so only the missing replies tell it from a person.
    private val advert = Sender("علی بابا مارکت", SearchTie(personal = true), daysAgo = 0.1)
    private val friend = Sender("علي رضایی", SearchTie(personal = true, sent = 25), daysAgo = 2.0)
    private val brother = Sender("امیرعلی", SearchTie(personal = true, sent = 30), daysAgo = 1.0)
    private val colleague = Sender("محسن بابایی", SearchTie(personal = true, sent = 6), daysAgo = 5.0)
    private val everyone = listOf(advert, brother, friend, father, colleague)

    private fun age(days: Double) = (days * 24 * 60 * 60 * 1000).toLong()

    private fun match(id: Long, title: String, threadId: Long) =
        SearchMatch(SearchResult(id, title, "", "", threadId, ""))

    private fun rankPeople(query: String, people: List<Sender> = everyone, opened: Map<String, Int> = emptyMap()) =
        people.mapIndexedNotNull { index, person ->
            val strength = nameStrength(SearchQuery(query), person.name)
            if (strength == 0.0) return@mapIndexedNotNull null
            val tie = person.tie.copy(opened = opened[person.name] ?: 0)
            val match = match(CONVERSATION_SEARCH_RESULT_ID, person.name, index + 1L)
            RankedMatch(match, strength, searchScore(strength, tie, age(person.daysAgo)))
        }

    private fun names(query: String, opened: Map<String, Int> = emptyMap()) =
        orderSearchResults(rankPeople(query, opened = opened), emptyList(), PAGE).map { it.result.title }

    private fun message(id: Long, threadId: Long, score: Double) =
        RankedMatch(match(id, "T$threadId", threadId), 1.0, score)

    private fun ids(messages: List<RankedMatch>, people: List<RankedMatch> = emptyList(), page: Int = PAGE) =
        orderSearchResults(people, messages, page).map { it.result.messageId }

    @Test
    fun `someone the user writes to comes before a newer advert with the word in its name`() {
        assertEquals(listOf(father.name, colleague.name, advert.name), names("بابا"))
        assertEquals(listOf(friend.name, advert.name, brother.name), names("علی"))
    }

    @Test
    fun `the advert is still first when the query names it`() {
        listOf("علی بابا", "علی‌بابا", "مارکت").forEach { assertEquals(it, advert.name, names(it).first()) }
    }

    @Test
    fun `a name answers best from its first word`() {
        fun strength(name: String) = nameStrength(SearchQuery("dad"), name)
        val names = listOf("❤️ Dad ❤️", "Dad (mobile)", "Dadford", "Mum and Dad", "Joe Dadson", "Soudad", "Mum")
        val strengths = names.map(::strength)
        assertEquals(strengths.sortedDescending(), strengths)
        assertEquals(names.size, strengths.distinct().size)
        assertEquals(1.0, strengths.first(), 0.0)
        assertEquals(0.0, strengths.last(), 0.0)
        val insideMarkedWord = nameStrength(SearchQuery("حمد"), "مُحَمَّد")
        assertEquals("a mark is part of its word", strength("Soudad"), insideMarkedWord, 0.0)
    }

    @Test
    fun `opening a result lifts it next time, one tap never past someone close`() {
        assertEquals(friend.name, names("علی", mapOf(advert.name to 1)).first())
        assertEquals(advert.name, names("علی", mapOf(advert.name to 3)).first())
        assertEquals(father.name, names("بابا", mapOf(advert.name to 3)).first())
    }

    @Test
    fun `a pin outweighs a newer message, and closeness has a limit`() {
        val pinnedAndQuiet = searchScore(1.0, SearchTie(personal = true, pinned = true), age(90.0))
        assertTrue(pinnedAndQuiet > searchScore(1.0, SearchTie(personal = true), age(0.0)))
        val close = SearchTie(personal = true, pinned = true, sent = 30)
        assertEquals(searchScore(1.0, close, null), searchScore(1.0, close.copy(sent = 3_000), null), 0.0)
    }

    @Test
    fun `equal results stay newest first, and a future date is not better than now`() {
        fun score(days: Double?) = searchScore(1.0, SearchTie(), days?.let(::age))
        assertTrue(score(0.0) > score(1.0) && score(1.0) > score(400.0) && score(400.0) > score(null))
        assertEquals(score(0.0), score(-1.0), 0.0)
    }

    @Test
    fun `a one-time code leads while it works and gives way after`() {
        val fresh = searchScore(1.0, SearchTie(), 0)
        val fromAFriend = searchScore(1.0, SearchTie(personal = true, sent = 30), age(40.0))
        assertTrue(oneTimeCodeScore(fresh, ageMillis = 60_000) > fromAFriend)
        assertTrue(oneTimeCodeScore(fresh, ageMillis = age(1.0)) < fromAFriend / 2)
    }

    @Test
    fun `a conversation's messages stay together, best first`() {
        val messages = listOf(message(1, 7, 50.0), message(2, 8, 60.0), message(3, 7, 90.0), message(4, 8, 40.0))
        assertEquals(listOf(3L, 1L, 2L, 4L), ids(messages))
    }

    @Test
    fun `the next page adds below and moves nothing already shown`() {
        val first = listOf(message(1, 7, 50.0), message(2, 8, 60.0))
        val next = listOf(message(3, 9, 99.0), message(4, 7, 98.0))
        assertEquals(listOf(2L, 1L), ids(first, page = 2))
        assertEquals(listOf(2L, 1L, 4L, 3L), ids(first + next, page = 2))
    }

    @Test
    fun `people lead unless the query is only inside a name and a message answers it better`() {
        val message = message(1, 7, score = 70.0)
        fun firstIsPerson(query: String) =
            orderSearchResults(rankPeople(query, listOf(colleague)), listOf(message), PAGE).first().person
        assertTrue("starts a word", firstIsPerson("بابا"))
        assertTrue("inside a word", !firstIsPerson("ابا"))
    }

    private companion object {
        const val PAGE = 100
    }
}
