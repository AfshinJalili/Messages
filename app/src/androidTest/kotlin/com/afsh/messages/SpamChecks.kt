package com.afsh.messages

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.commons.extensions.isNumberBlocked
import com.afsh.messages.databases.MessagesDatabase
import com.afsh.messages.helpers.BLOCK_REASON_KEYWORD
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.SpamBackfill
import com.afsh.messages.models.SpamMessage
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Spam markers and previews in an in-memory database, so a reconcile from a neighbouring check cannot remove the
 * fixtures. Checks that read Telephony insert their own SMS (and, for the blocked sender, a block-list entry) and
 * delete them afterwards; they need the default SMS role. Nothing is sent.
 */
@RunWith(AndroidJUnit4::class)
class SpamChecks {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    /** The in-memory database and the conversation owner over it and the real Telephony provider. */
    private class Spam(val database: MessagesDatabase) {
        val repository: ConversationRepository = conversationRepository(database)
        val messages get() = database.MessagesDao()
        val conversations get() = database.ConversationsDao()

        fun markSpam(id: Long, threadId: Long) {
            messages.insertSpamMarker(SpamMessage(id = id, threadId = threadId, reason = BLOCK_REASON_KEYWORD))
            repository.refreshPreview(threadId)
        }

        fun inbox(threadId: Long) = conversations.getNonArchived().singleOrNull { it.threadId == threadId }
    }

    private fun withSpam(block: (Spam) -> Unit) = withInMemoryDatabase { block(Spam(it)) }

    private fun conversation(
        threadId: Long,
        messageCount: Int,
        archived: Boolean = false,
        snippet: String = "provider snippet",
    ) = fixtureConversation(
        threadId, "Spam fixture", snippet = snippet, date = 500, read = false, phone = "5550100777",
        archived = archived, messageCount = messageCount,
    )

    private fun message(id: Long, threadId: Long, body: String, date: Int, isMMS: Boolean = false) =
        fixtureMessage(id, body, threadId = threadId, date = date, read = false, isMms = isMMS)

    /** Runs [block] with [sms] in Telephony, and deletes them afterwards. */
    private fun withSms(vararg sms: () -> ProviderSms, block: (List<ProviderSms>) -> Unit) {
        val stored = mutableListOf<ProviderSms>()
        try {
            sms.forEach { stored += it() }
            block(stored)
        } finally {
            stored.forEach { it.delete() }
        }
    }

    @Test
    fun spamOnlyThreadIsHiddenUntilMarkerIsRemoved() = withSpam { spam ->
        val threadId = Long.MAX_VALUE - 301
        val spamId = Long.MAX_VALUE - 3011
        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 1))
        spam.messages.insertOrUpdate(message(spamId, threadId, "win a prize", 500))
        spam.repository.refreshPreview(threadId)
        check(spam.inbox(threadId) != null) { "An unmarked thread must be visible" }

        spam.markSpam(spamId, threadId)
        check(spam.inbox(threadId) == null) { "A thread whose only message is spam must be hidden" }

        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 1))
        check(spam.inbox(threadId) == null) { "A reconciler overwrite must not reveal a hidden thread" }
        check(spam.conversations.getAll().any { it.threadId == threadId }) { "The reconciler must still see hidden rows" }

        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 1, archived = true))
        check(spam.conversations.getAllArchived().none { it.threadId == threadId }) {
            "Hidden spam threads must not show in the archive either"
        }
        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 1))

        spam.messages.deleteSpamMarker(spamId)
        spam.repository.refreshPreview(threadId)
        check(spam.inbox(threadId) != null) { "Removing the marker must reveal the thread" }
    }

    @Test
    fun mixedThreadStaysVisibleWithLatestRealMessage() = withSpam { spam ->
        val threadId = Long.MAX_VALUE - 302
        val realId = Long.MAX_VALUE - 3021
        val spamId = Long.MAX_VALUE - 3022
        // Telephony's snippet names its newest message, the spam one.
        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 2, snippet = "spam"))
        spam.messages.insertOrUpdate(message(realId, threadId, "real", 100))
        spam.messages.insertOrUpdate(message(spamId, threadId, "spam", 500))
        spam.markSpam(spamId, threadId)

        val row = checkNotNull(spam.inbox(threadId)) { "A thread with a real message must stay visible" }
        check(row.snippet == "real") { "Snippet must skip spam, was ${row.snippet}" }
        check(row.date == 100) { "Date must skip spam, was ${row.date}" }
    }

    @Test
    fun uncertainCountsKeepThreadVisible() = withSpam { spam ->
        val threadId = Long.MAX_VALUE - 303
        val spamId = Long.MAX_VALUE - 3031
        spam.markSpam(spamId, threadId)
        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 0))
        check(spam.inbox(threadId) != null) { "An unfilled message count must keep the thread visible" }

        // Telephony counts MMS too, so an MMS in a spam SMS thread leaves the count above the markers.
        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 2))
        check(spam.inbox(threadId) != null) { "An unmarked message must keep the thread visible" }
    }

    @Test
    fun spamMarkerDoesNotApplyToMmsWithSameId() = withSpam { spam ->
        val threadId = Long.MAX_VALUE - 304
        val sharedId = Long.MAX_VALUE - 3041
        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 2))
        spam.messages.insertOrUpdate(message(sharedId, threadId, "picture", 500, isMMS = true))
        spam.markSpam(sharedId, threadId)
        check(spam.inbox(threadId)?.snippet == "picture") { "An MMS must not be treated as spam by an SMS marker" }
    }

    @Test
    fun deletingThreadMessagesClearsMarkers() = withSpam { spam ->
        val threadId = Long.MAX_VALUE - 305
        val spamId = Long.MAX_VALUE - 3051
        spam.repository.insertOrUpdate(conversation(threadId, messageCount = 1))
        spam.markSpam(spamId, threadId)
        check(spam.inbox(threadId) == null)

        spam.messages.deleteThreadMessages(threadId)
        spam.repository.refreshPreview(threadId)
        check(spam.inbox(threadId) != null) { "Deleting a thread's messages must remove its spam markers" }
    }

    @Test
    fun threadReadLeavesSpamUnread() = withSpam { spam ->
        val threadId = Long.MAX_VALUE - 306
        val realId = Long.MAX_VALUE - 3061
        val spamId = Long.MAX_VALUE - 3062
        spam.messages.insertOrUpdate(message(realId, threadId, "real", 100))
        spam.messages.insertOrUpdate(message(spamId, threadId, "spam", 500))
        spam.markSpam(spamId, threadId)

        spam.messages.markThreadRead(threadId)
        val read = spam.messages.getThreadMessages(threadId).associate { it.id to it.read }
        check(read[realId] == true) { "Real messages must be marked read" }
        check(read[spamId] == false) { "Spam must stay unread for the Spam screen badge" }
    }

    @Test
    fun unreadSpamMovesFromThreadCountToSpamCount() = withSpam { spam ->
        withSms({ ProviderSms(context, uniqueTestNumber(), "Spam check: unread offer") }) { (sms) ->
            check(spam.repository.unreadCountsByThread()[sms.threadId] == 1) { "The unread SMS must count before it is marked" }
            check(spam.repository.unreadSpamCounts()[sms.threadId] == null)

            spam.markSpam(sms.id, sms.threadId)
            check(spam.repository.unreadCountsByThread()[sms.threadId] == null) { "Spam must not count as unread in the inbox" }
            check(spam.repository.unreadSpamCounts()[sms.threadId] == 1) { "Spam must count as unread spam" }
        }
    }

    @Test
    fun backfillMatchesAnSmsFromABlockedSender() {
        val address = uniqueTestNumber()
        val blocked = checkNotNull(
            context.contentResolver.insert(
                BlockedNumbers.CONTENT_URI,
                ContentValues().apply { put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, address) },
            ),
        ) { "Android refused the block-list entry; is this the default SMS app?" }
        try {
            check(context.isNumberBlocked(address)) { "The sender must be on Android's block list" }
            withSms({ ProviderSms(context, address, "Spam check: blocked sender") }) { (sms) ->
                val match = SpamBackfill.findStored(context, sms.threadId, sms.body, sms.date + 30_000)
                check(match?.id == sms.id && !match.isMms) { "Expected SMS ${sms.id} from a blocked sender, found ${match?.id}" }
            }
        } finally {
            context.contentResolver.delete(blocked, null, null)
            BlockedNumberContract.unblock(context, address)
        }
    }

    @Test
    fun spamScreenListsMarkedSmsAndSkipsOrphans() = withSpam { spam ->
        withSms({ ProviderSms(context, uniqueTestNumber(), "Spam check: listed") }) { (sms) ->
            val orphanId = Long.MAX_VALUE - 3071
            spam.markSpam(sms.id, sms.threadId)
            spam.markSpam(orphanId, Long.MAX_VALUE - 307)
            val threads = spam.repository.spamThreads()
            val row = checkNotNull(threads.singleOrNull { it.threadId == sms.threadId }) { "A marked SMS must be listed" }
            check(row.messageIds == listOf(sms.id) && row.snippet == sms.body) { "Row must show only the marked SMS, was $row" }
            check(threads.none { orphanId in it.messageIds }) { "A marker without an SMS must not be listed" }
        }
    }

    @Test
    fun backfillMatchesTheStoredSmsInsteadOfInsertingACopy() {
        val address = uniqueTestNumber()
        val body = "Spam check: stored copy"
        val received = { ProviderSms(context, address, body) }
        // The user's own reply with the same words, a moment later, is not the copy's source.
        val sent = { ProviderSms(context, address, body, read = true, date = System.currentTimeMillis() + 1_000, box = Telephony.Sms.Sent.CONTENT_URI) }
        withSms(received, sent) { (sms) ->
            // The legacy copy's timestamp was taken a moment after the SMS was stored.
            val match = SpamBackfill.findStored(context, sms.threadId, sms.body, sms.date + 30_000)
            check(match?.id == sms.id && !match.isMms) { "Expected SMS ${sms.id}, found ${match?.id}" }
        }
    }

    @Test
    fun orphanMarkersAreRemovedAndRealOnesKept() = withSpam { spam ->
        withSms({ ProviderSms(context, uniqueTestNumber(), "Spam check: kept marker") }) { (sms) ->
            val orphanId = Long.MAX_VALUE - 3081
            spam.markSpam(sms.id, sms.threadId)
            spam.markSpam(orphanId, Long.MAX_VALUE - 308)
            spam.repository.removeOrphanSpamMarkers()
            val left = spam.messages.getSpamIds().toSet()
            check(orphanId !in left) { "A marker whose SMS is gone must be removed" }
            check(sms.id in left) { "Markers of existing SMS must stay" }
        }
    }
}
