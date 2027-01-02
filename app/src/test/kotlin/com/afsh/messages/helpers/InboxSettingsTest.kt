package com.afsh.messages.helpers

import com.afsh.messages.extensions.config
import com.afsh.messages.models.Conversation
import com.afsh.messages.receivers.PreferencesContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings the inbox reads, on in-memory preferences: pins, swipe actions, and per-message stars and reactions. */
class InboxSettingsTest {
    private val config = PreferencesContext().config

    private fun conversation(threadId: Long, date: Int) = Conversation(
        threadId = threadId, snippet = "hi", date = date, read = true, title = "T$threadId", photoUri = "",
        isGroupConversation = false, phoneNumber = "$threadId",
    )

    @Test
    fun `pinned conversations keep pin order, newest pin first`() {
        config.pinnedConversations = linkedSetOf("3", "1")
        config.addPinnedConversationByThreadId(2)
        assertEquals(listOf("3", "1", "2"), config.pinnedConversations.toList())

        val sorted = listOf(conversation(1, 50), conversation(2, 10), conversation(3, 99), conversation(4, 100))
            .sortedForInbox(config.pinnedConversations)
        // Newest pin first, then the rest by date; recency never reorders the pinned block.
        assertEquals(listOf(2L, 1L, 3L, 4L), sorted.map { it.threadId })
    }

    @Test
    fun `swipe settings are physical directions and archive goes dead where the provider cannot archive`() {
        config.isArchiveAvailable = true
        config.swipeLeftAction = SwipeAction.ARCHIVE
        config.swipeRightAction = SwipeAction.DELETE
        assertEquals(SwipeAction.ARCHIVE, config.swipeAction(towardsRight = false))
        assertEquals(SwipeAction.DELETE, config.swipeAction(towardsRight = true))

        config.isArchiveAvailable = false
        assertEquals(SwipeAction.NONE, config.swipeAction(towardsRight = false))
        assertEquals(SwipeAction.DELETE, config.swipeAction(towardsRight = true))
    }

    @Test
    fun `what was opened from search counts per query, however it is spelled, until the history is cleared`() {
        config.addRecentSearch("علی")
        config.addOpenedSearchResult("علی", threadId = 5)
        config.addOpenedSearchResult(" علي ", threadId = 5)
        config.addOpenedSearchResult("علی", threadId = 6)
        config.addOpenedSearchResult("علی بابا", threadId = 7)
        assertEquals(mapOf(5L to 2, 6L to 1), config.openedFromSearch("علی"))
        assertEquals(mapOf(7L to 1), config.openedFromSearch("علی‌بابا "))
        assertEquals(emptyMap<Long, Int>(), config.openedFromSearch("ع"))

        config.clearSearchHistory()
        assertEquals(emptyMap<Long, Int>(), config.openedFromSearch("علی"))
        assertEquals(emptyList<String>(), config.recentSearches)
    }

    @Test
    fun `removing one recent search drops only that query and its opened boost`() {
        config.addRecentSearch("پدر")
        config.addRecentSearch("naser")
        config.addOpenedSearchResult("پدر", threadId = 10)
        config.addOpenedSearchResult("naser", threadId = 11)

        config.removeRecentSearch("پدر")
        assertEquals(listOf("naser"), config.recentSearches)
        assertEquals(emptyMap<Long, Int>(), config.openedFromSearch("پدر"))
        assertEquals(mapOf(11L to 1), config.openedFromSearch("naser"))
    }

    /** SMS and MMS ids are separate sequences that overlap: a star or reaction names its transport. */
    @Test
    fun `stars and reactions keep SMS and MMS with the same id apart`() {
        val id = 123L
        config.setMessageStarred(id, false, true)
        assertTrue(config.isMessageStarred(id, false))
        assertFalse("Starring SMS also stars unrelated MMS with the same provider ID", config.isMessageStarred(id, true))
        config.setMessageReaction(id, false, "👍")
        assertEquals("👍", config.getMessageReaction(id, false))
        assertNull("SMS reaction leaks to MMS", config.getMessageReaction(id, true))

        config.setMessageStarred(id, true, true)
        config.setMessageStarred(id, false, false)
        assertTrue(config.isMessageStarred(id, true))
        assertFalse(config.isMessageStarred(id, false))
        config.setMessageReaction(id, true, "❤️")
        config.setMessageReaction(id, false, null)
        assertEquals("❤️", config.getMessageReaction(id, true))
        assertNull(config.getMessageReaction(id, false))
    }
}
