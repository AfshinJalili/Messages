package com.afsh.messages.ui.forward

import com.afsh.messages.helpers.ContactNumber
import com.afsh.messages.helpers.SearchQuery
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.inbox.InboxRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardStateTest {
    private fun chat(id: Long, title: String, number: String, archived: Boolean = false) = InboxRow(
        Conversation(
            threadId = id, snippet = "", date = 1, read = true, title = title, photoUri = "",
            isGroupConversation = false, phoneNumber = number, isArchived = archived,
        ),
        draft = null, pinned = false, muted = false,
    )

    private val sara = chat(1, "سارا کریمی", "+989121112233")
    private val archived = chat(2, "Sam Old", "+989123334455", archived = true)
    private val targets = ForwardTargets(
        chats = listOf(sara, archived),
        contacts = listOf(
            ContactNumber("سارا کریمی", "0912 111 2233", ""),
            ContactNumber("Reza", "09350001122", "", label = "Work"),
        ),
    )

    private fun find(text: String) = targets.find(SearchQuery(text), text)

    @Test
    fun `without a search it is the inbox, without the archive or the contacts`() {
        assertEquals(listOf(sara), find("").chats)
        assertTrue(find("").contacts.isEmpty())
    }

    @Test
    fun `a search finds archived chats, and contacts only when they have no chat`() {
        assertEquals(listOf(archived), find("sam").chats)
        assertEquals(listOf(sara), find("سارا").chats)
        assertTrue("Sara is already there as a chat", find("سارا").contacts.isEmpty())
        val reza = find("reza").contacts.single()
        assertEquals("Reza", reza.conversation.title)
        assertEquals("Work · 09350001122", reza.conversation.snippet)
        assertTrue("Never taken for a stored thread", reza.threadId < 0)
    }

    @Test
    fun `ticks keep their order and survive a new search`() {
        val ticked = ForwardUiState(chats = listOf(sara, archived)).toggled(archived).toggled(sara)
        assertTrue(ticked.choosing)
        val searched = ticked.copy(query = "x", chats = emptyList())
        assertEquals(listOf(archived, sara), searched.chosen)
        assertFalse(searched.toggled(archived).isChosen(archived))
    }
}
