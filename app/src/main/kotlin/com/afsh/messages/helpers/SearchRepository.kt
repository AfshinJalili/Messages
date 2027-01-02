package com.afsh.messages.helpers

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.extractOtpCode
import com.afsh.messages.extensions.messageSearchResult
import com.afsh.messages.interfaces.ConversationsDao
import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.Message
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import com.afsh.messages.ui.components.conversationListTimestamp
import com.afsh.messages.ui.search.SEARCH_PAGE

/** In the order of [orderSearchResults]; browsed photos newest first. The flags are as in [MessageHits]. */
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
    private val pinned: () -> Set<String> = { context.config.pinnedConversations },
) {
    private val context = context.applicationContext

    /**
     * The newest [limit] messages with [query] in their text or an attachment's name, and everyone it names. A
     * blank query browses instead: conversations, or photos when messages are asked for. [opened] is how often each
     * conversation was opened from this query before.
     */
    suspend fun search(
        query: String,
        includeMessageResults: Boolean = true,
        mediaOnly: Boolean = false,
        limit: Int = DEFAULT_SEARCH_LIMIT,
        opened: Map<Long, Int> = emptyMap(),
    ): SearchResults = withContext(Dispatchers.IO) {
        val wanted = SearchQuery(query)
        val browsePhotos = wanted.isBlank && includeMessageResults
        // A locked chat is found by its code alone.
        val locked = ChatLock.from(context).threads
        val book = contacts()
        val searchableConversations =
            if (browsePhotos) null else conversations.getSearchablePeople().map { it.toConversation() }
        val labelSource = searchableConversations ?: conversations.getAll()
        val labels = ContactNumbers(book).labelsToTellApart(
            labelSource.filterNot { it.isGroupConversation }.associate { it.threadId to it.phoneNumber },
        )
        val ranker = if (browsePhotos) {
            null
        } else {
            Ranker(wanted, opened, book, labels, locked, searchableConversations.orEmpty())
        }
        val people = ranker?.people().orEmpty()
        ensureActive()
        if (!includeMessageResults) {
            return@withContext SearchResults(orderSearchResults(people, emptyList(), SEARCH_PAGE))
        }

        val kind = when {
            browsePhotos -> MessageKind.WITH_PHOTO
            mediaOnly -> MessageKind.WITH_MEDIA
            else -> MessageKind.ALL
        }
        val found = messages.find(wanted, limit, kind) { ensureActive() }
        val loaded = messages.load(found.hits).filterNot { it.threadId in locked }
        val matches = if (ranker == null) {
            loaded.map { messageMatch(it, wanted, labels[it.threadId]) }
        } else {
            orderSearchResults(people, loaded.map(ranker::message), SEARCH_PAGE)
        }
        SearchResults(matches, found.more, found.historyFailed)
    }

    /** Scores what [query] finds. Blocking: reads the conversations and what is known of each. */
    private inner class Ranker(
        private val query: SearchQuery,
        private val opened: Map<Long, Int>,
        private val book: List<ContactNumber>,
        private val labels: Map<Long, String>,
        locked: Set<Long>,
        searchable: List<Conversation>,
    ) {
        private val now = System.currentTimeMillis()
        private val all = searchable.filterNot { it.threadId in locked }
        private val byThread = all.associateBy { it.threadId }
        private val sent = conversations.getSentCounts().associate { it.threadId to it.sentCount }
        private val pinnedThreads = pinned()

        fun people(): List<RankedMatch> {
            if (query.isBlank) return all.newestPerNumber().map(::person)
            val found = all.filter { it.isFoundBy(query) }.newestPerNumber()
            val shown = found.filterNot { it.isGroupConversation }.map { it.phoneNumber }
            return found.map(::person) + contactsWithoutConversation(book, shown, query).map(::contact)
        }

        fun message(message: Message): RankedMatch {
            val match = messageMatch(message, query, labels[message.threadId])
            val conversation = byThread[message.threadId]
            val age = now - message.millis()
            val strength = textStrength(query, match.result.snippet)
            val score = searchScore(strength, tie(message.threadId, conversation), age)
            val oneTimeCode = message.isReceivedMessage() &&
                conversation?.category() == InboxFilter.BUSINESS && message.body.extractOtpCode() != null
            return RankedMatch(match, strength, if (oneTimeCode) oneTimeCodeScore(score, age) else score)
        }

        private fun person(conversation: Conversation): RankedMatch {
            // The date the row shows: the conversation's own may be that of a hidden spam message.
            val age = now - conversation.date * MILLIS_PER_SECOND
            val strength = personStrength(conversation.title)
            val score = searchScore(strength, tie(conversation.threadId, conversation), age)
            return RankedMatch(conversationMatch(conversation, labels[conversation.threadId]), strength, score)
        }

        private fun contact(contact: ContactNumber): RankedMatch {
            val strength = personStrength(contact.name)
            return RankedMatch(contactMatch(contact), strength, searchScore(strength, SearchTie(personal = true), null))
        }

        /** Someone the query finds but does not name was found by their number. */
        private fun personStrength(name: String) = when (val strength = nameStrength(query, name)) {
            0.0 -> if (query.isBlank) 0.0 else NUMBER_STRENGTH
            else -> strength
        }

        private fun tie(threadId: Long, conversation: Conversation?) = SearchTie(
            personal = conversation?.category() == InboxFilter.PERSONAL,
            pinned = threadId.toString() in pinnedThreads,
            sent = sent[threadId] ?: 0,
            opened = opened[threadId] ?: 0,
        )
    }

    private fun conversationMatch(conversation: Conversation, numberLabel: String?) = SearchMatch(
        SearchResult(
            messageId = CONVERSATION_SEARCH_RESULT_ID,
            title = conversation.title,
            snippet = conversation.phoneNumber,
            date = conversationListTimestamp(context, conversation.date * 1000L),
            threadId = conversation.threadId,
            photoUri = conversation.photoUri,
            numberLabel = numberLabel,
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
                it.copy(numberLabel = numberLabel, snippet = snippet)
            },
            media = attachments.isNotEmpty(),
            photo = attachments.any { it.isPhoto() },
        )
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000L
        const val DEFAULT_SEARCH_LIMIT = 500
    }
}
