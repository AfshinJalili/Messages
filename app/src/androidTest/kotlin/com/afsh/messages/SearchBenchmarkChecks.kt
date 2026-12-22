package com.afsh.messages

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.helpers.BLOCK_REASON_KEYWORD
import com.afsh.messages.helpers.MESSAGES_LIMIT
import com.afsh.messages.helpers.MessageSearch
import com.afsh.messages.helpers.SearchQuery
import com.afsh.messages.helpers.TelephonyReader
import com.afsh.messages.helpers.readContactNumbers
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.MessageAttachment
import com.afsh.messages.models.RecycleBinMessage
import com.afsh.messages.models.SpamMessage
import com.afsh.messages.search.SearchCorpus
import com.afsh.messages.ui.search.SEARCH_PAGE
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The search benchmark on a device: the corpus through real Room, and a real Telephony and contacts provider. */
@RunWith(AndroidJUnit4::class)
class SearchBenchmarkChecks {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    /** Stores every distinct text once, then asks each query and compares the full set of ids it brings back. */
    @Test fun corpusThroughRoomFindsEachTextAndNoOther() = withInMemoryDatabase { database ->
        val cases = SearchCorpus.textCases.filterIndexed { index, _ -> index % CASE_STEP == 0 }
        val ids = cases.map { it.stored }.distinct().withIndex().associate { (index, text) -> text to index + 1L }
        ids.entries.chunked(INSERTED_AT_ONCE).forEach { chunk ->
            database.MessagesDao().insertMessages(*chunk.map { (text, id) -> fixtureMessage(id, text, threadId = id) }.toTypedArray())
        }
        ids.forEach { (text, id) -> database.ConversationsDao().insertOrUpdate(fixtureConversation(id, text, phone = "").copy(previewSnippet = text)) }
        val search = cachedSearch(database)
        val wrong = cases.groupBy { it.query }.entries.take(QUERIES).flatMap { (query, asked) ->
            val matches = runBlocking { search.search(query).matches }
            val messages = matches.filterNot { it.person }.map { it.result.messageId }.toSet()
            val people = matches.filter { it.person }.map { it.result.threadId }.toSet()
            asked.filter { case -> (ids.getValue(case.stored) in messages) != case.found || (ids.getValue(case.stored) in people) != case.found }
        }
        assertTrue("${wrong.size} wrong, such as ${wrong.take(5)}", wrong.isEmpty())
    }

    @Test fun mailboxIsSearchedPastTheCacheAndQuickly() = withInMemoryDatabase { database ->
        val mailbox = SearchCorpus.mailbox(MAILBOX_SIZE)
        val stored = mailbox.mail.associateWith { mail ->
            val attachments = listOfNotNull(mail.filename?.let { Attachment(null, mail.key.id, "", if (mail.image) "image/jpeg" else "application/pdf", 0, 0, it) })
            fixtureMessage(
                mail.key.id, mail.body, mail.threadId, mail.date, isMms = mail.key.isMms,
                attachment = if (mail.key.isMms) MessageAttachment(mail.key.id, mail.body, ArrayList(attachments)) else null,
            )
        }
        val dao = database.MessagesDao()
        stored.filterKeys { it.cached }.values.chunked(INSERTED_AT_ONCE).forEach { dao.insertMessages(*it.toTypedArray()) }
        mailbox.mail.filter { it.recycled }.forEach { dao.insertRecycleBinEntry(RecycleBinMessage(it.key.id, it.key.isMms, 1)) }
        mailbox.mail.filter { it.spam }.forEach { dao.insertSpamMarker(SpamMessage(it.key.id, it.threadId, BLOCK_REASON_KEYWORD)) }
        val history = FixtureHistory(stored.values.toList())
        val search = MessageSearch.from(context, dao, history)
        mailbox.cases.forEach { case ->
            val started = System.nanoTime()
            val found = case.threadId?.let { search.inThread(it, SearchQuery(case.query)).map { message -> SearchCorpus.Key(message.id, message.isMMS) } }
                ?: search.find(SearchQuery(case.query), limit = SEARCH_PAGE).hits.map { SearchCorpus.Key(it.ref.id, it.ref.isMms) }
            report(case.about, started)
            assertEquals(case.about, case.expected, found)
        }
        val started = System.nanoTime()
        val page = search.find(SearchQuery("a"), limit = SEARCH_PAGE)
        report("one letter, first page", started)
        assertTrue(page.more && page.hits.size == SEARCH_PAGE)
    }

    /** Into the instrumentation output, which CI keeps. A time is not checked: emulators vary too much. */
    private fun report(what: String, startedNanos: Long) {
        val millis = (System.nanoTime() - startedNanos) / NANOS_PER_MILLI
        instrumentation.sendStatus(0, Bundle().apply { putString("search_benchmark", "$what: $millis ms over $MAILBOX_SIZE messages") })
    }

    /** The phone's store keeps every message; the app's cache only the newest [MESSAGES_LIMIT] of each conversation. */
    @Test fun oldMessagesInRealTelephonyAreFound() = withInMemoryDatabase { database ->
        val threadId = context.getThreadId("555${System.currentTimeMillis() % 100000000}31")
        val token = "Zanzibar${System.nanoTime()}"
        val start = System.currentTimeMillis() - 1_000_000
        fun insert(index: Int, body: String, type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX) =
            checkNotNull(context.contentResolver.insert(Telephony.Sms.CONTENT_URI, ContentValues().apply {
                put(Telephony.Sms.THREAD_ID, threadId)
                put(Telephony.Sms.ADDRESS, "5550131")
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, start + index * 1_000L)
                put(Telephony.Sms.TYPE, type)
                put(Telephony.Sms.READ, 1)
            }))
        val rows = ArrayList(listOf(insert(0, "علي $token"), insert(1, "draft $token", Telephony.Sms.MESSAGE_TYPE_DRAFT)))
        try {
            repeat(MESSAGES_LIMIT + 5) { rows += insert(it + 2, "filler $it") }
            database.MessagesDao().insertMessages(*TelephonyReader(context).getMessages(threadId, includeScheduledMessages = false).toTypedArray())
            val search = MessageSearch.from(context, database.MessagesDao())
            val query = SearchQuery("علی ${token.lowercase()} ")
            val everywhere = search.find(query, limit = SEARCH_PAGE)
            assertEquals(listOf(rows.first().lastPathSegment!!.toLong()), everywhere.hits.map { it.ref.id })
            assertTrue("The message must come from Telephony, not the cache", !everywhere.hits.single().cached && !everywhere.historyFailed)
            assertEquals("علي $token", search.inThread(threadId, query).single().body)
        } finally {
            rows.forEach { context.contentResolver.delete(it, null, null) }
        }
    }

    @Test fun oldMmsTextAndAttachmentNamesAreRead() {
        val threadId = context.getThreadId("555${System.currentTimeMillis() % 100000000}32")
        val mms = List(2) {
            checkNotNull(context.contentResolver.insert(Telephony.Mms.CONTENT_URI, ContentValues().apply {
                put(Telephony.Mms.THREAD_ID, threadId)
                put(Telephony.Mms.DATE, 1_700_000_000L + it)
                put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
                put(Telephony.Mms.READ, 1)
                put(Telephony.Mms.MESSAGE_TYPE, 132)
            }))
        }
        try {
            mms.forEachIndexed { index, uri ->
                val id = uri.lastPathSegment
                fun part(type: String, values: ContentValues.() -> Unit) = checkNotNull(
                    context.contentResolver.insert(android.net.Uri.parse("content://mms/$id/part"), ContentValues().apply {
                        put(Telephony.Mms.Part.CONTENT_TYPE, type)
                        values()
                    }),
                )
                part("text/plain") { put(Telephony.Mms.Part.TEXT, "body $index") }
                part("image/jpeg") { put(Telephony.Mms.Part.NAME, "photo$index.jpg") }
            }
            val reader = TelephonyReader(context)
            val refs = reader.searchRefs(threadId).sortedBy { it.date }
            assertEquals(mms.map { it.lastPathSegment!!.toLong() }, refs.map { it.id })
            val texts = reader.searchTexts(refs).sortedBy { it.id }
            assertEquals(listOf("body 0", "body 1"), texts.map { it.body })
            assertEquals(listOf(listOf("photo0.jpg"), listOf("photo1.jpg")), texts.map { text -> text.attachments.map { it.filename } })
            assertEquals(texts.map { it.id }, reader.getMessages(refs).map { it.id }.sorted())
        } finally {
            mms.forEach { context.contentResolver.delete(it, null, null) }
        }
    }

    @Test fun someoneInTheContactsWithoutAConversationIsFound() = withInMemoryDatabase { database ->
        val automation = instrumentation.uiAutomation
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CONTACTS)
        try {
            val insert = ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null).withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build()
            fun data(type: String, column: String, value: String) = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, type).withValue(column, value).build()
            val results = context.contentResolver.applyBatch(
                ContactsContract.AUTHORITY,
                arrayListOf(insert, data(StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME, "Fixture كيانوش"), data(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER, "+989120000317")),
            )
            try {
                val contacts = context.readContactNumbers()
                listOf("fixture کیانوش", "0912 000 0317").forEach { query ->
                    val found = runBlocking { cachedSearch(database, contacts = contacts).search(query).matches }
                    assertEquals(query, listOf("+989120000317"), found.map { it.result.contactNumber })
                }
            } finally {
                context.contentResolver.delete(checkNotNull(results.first().uri), null, null)
            }
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private companion object {
        /** Every nth case, coprime to the corpus's own patterns, so each topic is there. */
        const val CASE_STEP = 7
        const val QUERIES = 500
        const val INSERTED_AT_ONCE = 200
        const val MAILBOX_SIZE = 20_000
        const val NANOS_PER_MILLI = 1_000_000
    }
}
