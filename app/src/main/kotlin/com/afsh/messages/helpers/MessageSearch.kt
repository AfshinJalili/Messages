package com.afsh.messages.helpers

import android.content.Context
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.interfaces.MessagesDao
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.Message

/** A message's place in time and its identity: SMS and MMS ids overlap, so [key] takes in the transport. */
class MessageRef(val id: Long, val isMms: Boolean, val date: Int) {
    val key get() = messageSearchKey(id, isMms)
}

fun messageSearchKey(id: Long, isMms: Boolean): Long = (id shl 1) or (if (isMms) 1L else 0L)

/** The parts of a message that search reads. */
class SearchableMessage(
    val id: Long,
    val isMms: Boolean,
    val body: String,
    val attachments: List<Attachment> = emptyList(),
)

/** One store of messages. Blocking. Listing is cheap; texts are read only for the messages a search reaches. */
interface MessageIndex {
    /** Every message a search may show, in any order; of [threadId] alone when not null. */
    fun refs(threadId: Long?): List<MessageRef>

    /** The texts of [refs], in any order; one that is gone is left out. */
    fun texts(refs: List<MessageRef>): List<SearchableMessage>

    /** The whole messages of [refs], in any order; one that is gone is left out. */
    fun messages(refs: List<MessageRef>): List<Message>
}

/** Which messages a search looks at. */
enum class MessageKind { ALL, WITH_MEDIA, WITH_PHOTO }

/** A message that matched, and whether the app's cache has it. */
class MessageHit(val ref: MessageRef, val message: SearchableMessage, val cached: Boolean)

/**
 * [more] matches exist past the limit. [historyFailed]: the phone's own store could not be read, so older ones
 * may be missing.
 */
class MessageHits(val hits: List<MessageHit>, val more: Boolean, val historyFailed: Boolean)

/**
 * Searches messages newest first, and stops at the limit.
 *
 * Room holds only each conversation's recent messages (see [InboxImport]), so [cache] alone would miss older ones.
 * [history] is Telephony, which has them all; it is read only for messages the cache lacks. [hidden] gives the
 * [messageSearchKey]s that must not come back from there: recycled messages, and spam unless its own conversation
 * is searched.
 */
class MessageSearch(
    private val cache: MessageIndex,
    private val history: MessageIndex,
    private val hidden: (threadId: Long?) -> Set<Long>,
) {
    /** Blocking. [ensureActive] runs between chunks and may throw to stop a search nobody waits for. */
    fun find(
        query: SearchQuery,
        limit: Int,
        kind: MessageKind = MessageKind.ALL,
        threadId: Long? = null,
        ensureActive: () -> Unit = {},
    ): MessageHits {
        val cached = cache.refs(threadId)
        ensureActive()
        val known = cached.mapTo(HashSet(hidden(threadId))) { it.key }
        val older = runCatching { history.refs(threadId).filterNot { it.key in known } }
        ensureActive()

        val hits = ArrayList<MessageHit>()
        var historyFailed = older.isFailure
        val entries = cached.map { Entry(it, true) } + older.getOrDefault(emptyList()).map { Entry(it, false) }
        for (chunk in entries.sortedWith(NEWEST_FIRST).chunked(CHUNK)) {
            ensureActive()
            val texts = HashMap<Long, SearchableMessage>()
            fun keep(read: List<SearchableMessage>) =
                read.associateByTo(texts) { messageSearchKey(it.id, it.isMms) }
            val (inCache, inHistory) = chunk.partition { it.cached }
            if (inCache.isNotEmpty()) keep(cache.texts(inCache.map { it.ref }))
            if (inHistory.isNotEmpty()) {
                runCatching { history.texts(inHistory.map { it.ref }) }
                    .onSuccess(::keep)
                    .onFailure { historyFailed = true }
            }
            chunk.mapNotNullTo(hits) { entry ->
                texts[entry.ref.key]
                    ?.takeIf { it.isFound(query, kind) }
                    ?.let { MessageHit(entry.ref, it, entry.cached) }
            }
            if (hits.size > limit) return MessageHits(hits.take(limit), more = true, historyFailed)
        }
        return MessageHits(hits, more = false, historyFailed)
    }

    /**
     * Blocking. Every message of [threadId] whose text has [query], newest first. A conversation highlights text
     * alone, so an attachment's name is no match here.
     */
    fun inThread(threadId: Long, query: SearchQuery): List<Message> =
        load(find(query, limit = Int.MAX_VALUE, threadId = threadId).hits.filter { query.matches(it.message.body) })

    /** Blocking. The whole message of each hit, in the hits' order; one deleted meanwhile is left out. */
    fun load(hits: List<MessageHit>): List<Message> {
        val loaded = HashMap<Long, Message>()
        for (chunk in hits.chunked(CHUNK)) {
            val (inCache, inHistory) = chunk.partition { it.cached }
            val read = (if (inCache.isEmpty()) emptyList() else cache.messages(inCache.map { it.ref })) +
                (if (inHistory.isEmpty()) emptyList() else history.messages(inHistory.map { it.ref }))
            read.forEach { loaded[messageSearchKey(it.id, it.isMMS)] = it }
        }
        return hits.mapNotNull { loaded[it.ref.key] }
    }

    private fun SearchableMessage.isFound(query: SearchQuery, kind: MessageKind): Boolean {
        val wanted = when (kind) {
            MessageKind.ALL -> true
            MessageKind.WITH_MEDIA -> attachments.isNotEmpty()
            MessageKind.WITH_PHOTO -> attachments.any { it.isPhoto() }
        }
        return wanted && (query.isBlank || query.matches(body) || attachments.any { query.matches(it.filename) })
    }

    private class Entry(val ref: MessageRef, val cached: Boolean)

    companion object {
        /** The app's messages: Room's in front of Telephony's. */
        fun from(
            context: Context,
            dao: MessagesDao = context.messagesDB,
            history: MessageIndex = TelephonyIndex(TelephonyReader(context)),
        ) = MessageSearch(CachedIndex(dao), history) { threadId ->
            val hidden = dao.getRecycledRefs().mapTo(HashSet()) { it.key }
            if (threadId == null) dao.getSpamIds().forEach { hidden += messageSearchKey(it, isMms = false) }
            hidden
        }

        /** Messages read at once: few enough for one SQL IN list and for a quick stop. */
        private const val CHUNK = 500
        private val NEWEST_FIRST = compareByDescending<Entry> { it.ref.date }.thenByDescending { it.ref.id }
    }
}

private class CachedIndex(private val dao: MessagesDao) : MessageIndex {
    override fun refs(threadId: Long?) =
        if (threadId == null) dao.getSearchableRefs() else dao.getThreadRefs(threadId)

    override fun texts(refs: List<MessageRef>) = refs.groupBy { it.isMms }.flatMap { (isMms, group) ->
        dao.getSearchTexts(group.map { it.id }, isMms).map {
            SearchableMessage(it.id, isMms, it.body, it.attachment?.attachments.orEmpty())
        }
    }

    override fun messages(refs: List<MessageRef>): List<Message> {
        val keys = refs.mapTo(HashSet()) { it.key }
        // SMS and MMS ids overlap, so an id can bring its twin along.
        return dao.getMessagesWithIds(refs.map { it.id }.distinct())
            .filter { messageSearchKey(it.id, it.isMMS) in keys }
    }
}

private class TelephonyIndex(private val telephony: TelephonyReader) : MessageIndex {
    override fun refs(threadId: Long?) = telephony.searchRefs(threadId)
    override fun texts(refs: List<MessageRef>) = telephony.searchTexts(refs)
    override fun messages(refs: List<MessageRef>) = telephony.getMessages(refs)
}

fun Attachment.isPhoto() = mimetype.startsWith("image/")
