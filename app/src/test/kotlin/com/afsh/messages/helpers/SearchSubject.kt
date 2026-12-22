package com.afsh.messages.helpers

import com.afsh.commons.models.SimpleContact
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.Message
import com.afsh.messages.models.MessageAttachment
import com.afsh.messages.search.SearchCorpus
import com.afsh.messages.search.SearchCorpus.Mail
import com.afsh.messages.search.Surface
import com.afsh.messages.ui.newmessage.Person
import com.afsh.messages.ui.newmessage.PhoneChoice
import com.afsh.messages.ui.newmessage.matches

/** The rule each search page applies, over in-memory stores: what [SearchBenchmarkTest] puts the corpus through. */
class SearchSubject {
    fun finds(surface: Surface, stored: String, query: String): Boolean {
        val wanted = SearchQuery(query)
        return when (surface) {
            Surface.CHAT_NAME -> conversation(stored, "").isFoundBy(wanted)
            Surface.MESSAGE -> searchOf(Mail(KEY, 1, 1, stored)).find(wanted, limit = 1).hits.isNotEmpty()
            Surface.FILENAME -> {
                val mms = Mail(KEY.copy(isMms = true), 1, 1, "", filename = stored, cached = false)
                searchOf(mms).find(wanted, limit = 1).hits.isNotEmpty()
            }
            Surface.IN_CHAT -> searchOf(Mail(KEY, 1, 1, stored, cached = false)).inThread(1, wanted).isNotEmpty()
            Surface.NEW_MESSAGE -> Person(stored, "", emptyList()).matches(wanted)
        }
    }

    fun findsPerson(surface: Surface, name: String, number: String, query: String): Boolean =
        if (surface == Surface.NEW_MESSAGE) {
            Person(name, "", listOf(PhoneChoice(number, ""))).matches(SearchQuery(query))
        } else {
            conversation(name, number).isFoundBy(SearchQuery(query))
        }

    fun highlights(text: String, query: String): List<IntRange> = findSearchRanges(text, query)

    fun search(mailbox: SearchCorpus.Mailbox, query: String, threadId: Long?): List<SearchCorpus.Key> {
        val search = searchOf(*mailbox.mail.toTypedArray())
        val wanted = SearchQuery(query)
        if (threadId != null) return search.inThread(threadId, wanted).map { SearchCorpus.Key(it.id, it.isMMS) }
        return search.find(wanted, limit = Int.MAX_VALUE).hits.map { SearchCorpus.Key(it.ref.id, it.ref.isMms) }
    }

    fun searchOf(vararg mail: Mail) = MessageSearch(
        cache = FakeIndex(mail.filter { it.cached && !it.recycled }) { threadId, one -> threadId != null || !one.spam },
        // Telephony knows nothing of the bin or the app's spam marks.
        history = FakeIndex(mail.toList()) { _, _ -> true },
        hidden = { threadId ->
            mail.filter { it.recycled || (threadId == null && it.spam) }
                .mapTo(HashSet()) { messageSearchKey(it.key.id, it.key.isMms) }
        },
    )

    private fun conversation(title: String, number: String) = Conversation(1, "", 1, true, title, "", false, number)

    private companion object {
        val KEY = SearchCorpus.Key(1)
    }
}

/** A store of [mail] that shows what [shows] lets through. [textsRead] counts the messages whose text was read. */
class FakeIndex(private val mail: List<Mail>, private val shows: (Long?, Mail) -> Boolean) : MessageIndex {
    private val byKey = mail.associateBy { messageSearchKey(it.key.id, it.key.isMms) }
    var textsRead = 0
        private set

    override fun refs(threadId: Long?) = mail
        .filter { (threadId == null || it.threadId == threadId) && shows(threadId, it) }
        .map { MessageRef(it.key.id, it.key.isMms, it.date) }

    override fun texts(refs: List<MessageRef>): List<SearchableMessage> {
        textsRead += refs.size
        return refs.map { ref ->
            val one = byKey.getValue(ref.key)
            SearchableMessage(ref.id, ref.isMms, one.body, one.attachments())
        }
    }

    override fun messages(refs: List<MessageRef>) = refs.map { byKey.getValue(it.key).toMessage() }
}

private fun Mail.attachments(): List<Attachment> {
    val type = if (image) "image/jpeg" else "application/pdf"
    return listOfNotNull(filename?.let { Attachment(null, key.id, "", type, 0, 0, it) })
}

private fun Mail.toMessage() = Message(
    id = key.id, body = body, type = 1, status = -1, participants = ArrayList<SimpleContact>(), date = date,
    read = true,
    threadId = threadId, isMMS = key.isMms, attachment = MessageAttachment(key.id, body, ArrayList(attachments())),
    senderPhoneNumber = "", senderName = "", senderPhotoUri = "", subscriptionId = -1,
)
