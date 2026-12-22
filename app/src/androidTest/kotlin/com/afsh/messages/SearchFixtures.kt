package com.afsh.messages

import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.databases.MessagesDatabase
import com.afsh.messages.helpers.ContactNumber
import com.afsh.messages.helpers.MessageIndex
import com.afsh.messages.helpers.MessageRef
import com.afsh.messages.helpers.MessageSearch
import com.afsh.messages.helpers.SearchRepository
import com.afsh.messages.helpers.SearchableMessage
import com.afsh.messages.models.Message

/** A message store of [stored], in place of the phone's own; empty unless told otherwise. */
class FixtureHistory(private val stored: List<Message> = emptyList()) : MessageIndex {
    private fun named(refs: List<MessageRef>): List<Message> {
        val keys = refs.map { it.id to it.isMms }.toSet()
        return stored.filter { (it.id to it.isMMS) in keys }
    }

    override fun refs(threadId: Long?) =
        stored.filter { threadId == null || it.threadId == threadId }.map { MessageRef(it.id, it.isMMS, it.date) }

    override fun texts(refs: List<MessageRef>) =
        named(refs).map { SearchableMessage(it.id, it.isMMS, it.body, it.attachment?.attachments.orEmpty()) }

    override fun messages(refs: List<MessageRef>) = named(refs)
}

/** The inbox's search over [database] alone, or with a [history] and [contacts] of the check's own. */
fun cachedSearch(
    database: MessagesDatabase,
    history: MessageIndex = FixtureHistory(),
    contacts: List<ContactNumber> = emptyList(),
    pinned: Set<String> = emptySet(),
): SearchRepository {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val messages = MessageSearch.from(context, database.MessagesDao(), history)
    return SearchRepository(context, messages, database.ConversationsDao(), contacts = { contacts }, pinned = { pinned })
}
