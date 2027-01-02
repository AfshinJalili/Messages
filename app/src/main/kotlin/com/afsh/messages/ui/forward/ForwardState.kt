package com.afsh.messages.ui.forward

import androidx.compose.runtime.Immutable
import com.afsh.messages.helpers.ContactNumber
import com.afsh.messages.helpers.SearchQuery
import com.afsh.messages.helpers.contactsWithoutConversation
import com.afsh.messages.helpers.isFoundBy
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.inbox.InboxRow
import com.afsh.messages.ui.newmessage.isWritableAddress

/** [chats] as the inbox orders them, then the [contacts] the search found who have none yet. */
@Immutable
data class ForwardUiState(
    val loading: Boolean = true,
    val query: String = "",
    val chats: List<InboxRow> = emptyList(),
    val contacts: List<InboxRow> = emptyList(),
    /** Several are being chosen: a tap ticks a row instead of opening it. */
    val choosing: Boolean = false,
    /** In the order they were ticked. Kept as rows, since a new search may not show them. */
    val chosen: List<InboxRow> = emptyList(),
) {
    fun isChosen(row: InboxRow) = chosen.any { it.threadId == row.threadId }

    fun toggled(row: InboxRow): ForwardUiState = copy(
        choosing = true,
        chosen = if (isChosen(row)) chosen.filterNot { it.threadId == row.threadId } else chosen + row,
    )
}

sealed interface ForwardEvent {
    data object Back : ForwardEvent
    data class Search(val query: String) : ForwardEvent
    data class Open(val row: InboxRow) : ForwardEvent
    data class Toggle(val row: InboxRow) : ForwardEvent
    data object ChooseSeveral : ForwardEvent
    data object StopChoosing : ForwardEvent
    data object SendToChosen : ForwardEvent
}

/** Everyone messages can be sent on to. */
class ForwardTargets(private val chats: List<InboxRow>, private val contacts: List<ContactNumber>) {
    class Found(val chats: List<InboxRow>, val contacts: List<InboxRow>)

    private val assignedIds = mutableMapOf<String, Long>()
    private var nextNegativeId = -1L

    /**
     * Without a search, the inbox's conversations. With one, every conversation it finds, archived ones too, then the
     * contacts without a conversation, or the number itself when [typed] is one nobody has.
     */
    fun find(query: SearchQuery, typed: String): Found {
        if (query.isBlank) return Found(chats.filterNot { it.conversation.isArchived }, emptyList())
        val foundChats = chats.filter { it.conversation.isFoundBy(query) }
        val shown = chats.filterNot { it.conversation.isGroupConversation }.map { it.conversation.phoneNumber }
        val foundContacts = contactsWithoutConversation(contacts, shown, query)
            .map { newChat(it.number, it.name, it.photoUri, listOf(it.label, it.number).filter(String::isNotEmpty)) }
        val number = typed.trim()
        val unknown = foundChats.isEmpty() && foundContacts.isEmpty() && isWritableAddress(number)
        return Found(foundChats, if (unknown) listOf(newChat(number, number, "", emptyList())) else foundContacts)
    }

    /** A row for someone with no conversation yet; its id is negative and unique, never matching a thread's. */
    private fun newChat(number: String, name: String, photoUri: String, details: List<String>) = InboxRow(
        Conversation(
            threadId = synchronized(assignedIds) { assignedIds.getOrPut(number) { nextNegativeId-- } },
            snippet = details.joinToString(" · "),
            date = 0,
            read = true,
            title = name,
            photoUri = photoUri,
            isGroupConversation = false,
            phoneNumber = number,
        ),
        draft = null,
        pinned = false,
        muted = false,
    )
}
