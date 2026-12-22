package com.afsh.messages.helpers

import android.content.Context
import com.afsh.messages.ui.inbox.titleWithNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.messageSearchResult
import com.afsh.messages.interfaces.ConversationsDao
import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.Message
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import com.afsh.messages.ui.components.conversationListTimestamp

/** People first, then messages, newest first. [more] and [historyFailed] are as in [MessageHits]. */
class SearchResults(val matches: List<SearchMatch>, val more: Boolean = false, val historyFailed: Boolean = false)

/** Whether [query] is in the conversation's title, or in its number or sender name. */
internal fun Conversation.isFoundBy(query: SearchQuery) =
    query.matches(title) || query.matches(phoneNumber) || query.matchesNumber(phoneNumber)

/**
 * The inbox's search over conversations, contacts and messages. Recycled and spam messages are excluded before
 * results reach the UI.
 */
class SearchRepository(
    context: Context,
    private val messages: MessageSearch = MessageSearch.from(context.applicationContext),
    private val conversations: ConversationsDao = context.conversationsDB,
    private val contacts: () -> List<ContactNumber> = context.applicationContext::readContactNumbers,
) {
    private val context = context.applicationContext

    /**
     * The newest [limit] messages with [query] in their text or an attachment's name, and everyone it names. A
     * blank query browses instead: conversations, or photos when messages are asked for.
     */
    suspend fun search(
        query: String,
        includeMessageResults: Boolean = true,
        mediaOnly: Boolean = false,
        limit: Int = Int.MAX_VALUE,
    ): SearchResults = withContext(Dispatchers.IO) {
        val wanted = SearchQuery(query)
        val browsePhotos = wanted.isBlank && includeMessageResults
        val locked = ChatLock.from(context).threads
        val book = contacts()
        val labels = ContactNumbers(book).labelsToTellApart(
            conversations.getAll().filterNot { it.isGroupConversation }.associate { it.threadId to it.phoneNumber },
        )
        val people = if (browsePhotos) emptyList() else findPeople(wanted, book, labels)
        ensureActive()
        if (!includeMessageResults) return@withContext SearchResults(people.filterNot { it.result.threadId in locked })

        val kind = when {
            browsePhotos -> MessageKind.WITH_PHOTO
            mediaOnly -> MessageKind.WITH_MEDIA
            else -> MessageKind.ALL
        }
        val found = messages.find(wanted, limit, kind) { ensureActive() }
        val messageMatches = messages
            .load(found.hits)
            .filterNot { it.threadId in locked }
            .map { messageMatch(it, wanted, labels[it.threadId]) }
        SearchResults(
            people.filterNot { it.result.threadId in locked } + messageMatches,
            found.more,
            found.historyFailed,
        )
    }

    private fun findPeople(
        query: SearchQuery,
        book: List<ContactNumber>,
        labels: Map<Long, String>,
    ): List<SearchMatch> {
        val all = conversations.getSearchablePeople().map { it.toConversation() }
        if (query.isBlank) return all.map { conversationMatch(it, labels[it.threadId]) }
        val found = all.filter { it.isFoundBy(query) }
        val shown = found.filterNot { it.isGroupConversation }.map { it.phoneNumber }
        return found.map { conversationMatch(it, labels[it.threadId]) } +
            contactsWithoutConversation(book, shown, query).map(::contactMatch)
    }

    private fun conversationMatch(conversation: Conversation, numberLabel: String?) = SearchMatch(
        SearchResult(
            messageId = CONVERSATION_SEARCH_RESULT_ID,
            title = titleWithNumber(conversation.title, numberLabel),
            snippet = conversation.phoneNumber,
            date = conversationListTimestamp(context, conversation.date * 1000L),
            threadId = conversation.threadId,
            photoUri = conversation.photoUri,
        )
    )

    private fun contactMatch(contact: ContactNumber) = SearchMatch(
        SearchResult(
            messageId = CONVERSATION_SEARCH_RESULT_ID,
            title = contact.name,
            snippet = contact.number,
            date = "",
            threadId = 0L,
            photoUri = contact.photoUri,
            contactNumber = contact.number,
        )
    )

    private fun messageMatch(message: Message, query: SearchQuery, numberLabel: String?): SearchMatch {
        val attachments = message.attachment?.attachments.orEmpty()
        val filename = attachments.firstOrNull { query.isBlank || query.matches(it.filename) }?.filename
        val bodyMatches = query.isBlank || query.matches(message.body)
        val snippet = if (bodyMatches && message.body.isNotBlank()) message.body else filename.orEmpty()
        return SearchMatch(
            result = context.messageSearchResult(message).let {
                it.copy(title = titleWithNumber(it.title, numberLabel), snippet = snippet)
            },
            media = attachments.isNotEmpty(),
            photo = attachments.any { it.isPhoto() },
        )
    }
}
