package com.afsh.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.afsh.commons.extensions.getMyContactsCursor
import com.afsh.commons.helpers.SimpleContactsHelper
import com.afsh.commons.models.PhoneNumber
import com.afsh.commons.models.SimpleContact
import com.afsh.messages.extensions.getNameFromAddress
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.extensions.insertNewSMS
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.extensions.shouldUnarchive
import com.afsh.messages.helpers.CodeCleanup
import com.afsh.messages.helpers.ConversationPreview
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.IncomingSpamClassifier
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.models.Message
import com.afsh.messages.models.SpamMessage

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val appContext = context.applicationContext

        goAsyncInBackground {
            val decoded = Telephony.Sms.Intents.getMessagesFromIntent(intent).orEmpty().map { part ->
                part?.let { SmsPart(it.originatingAddress, it.messageBody, it.pseudoSubject, it.status) }
            }
            val unreadable = decoded.count { it == null }
            if (unreadable > 0) Log.w(TAG, "$unreadable of ${decoded.size} parts of an incoming SMS couldn't be read")
            val sms = assembleIncomingSms(decoded, unknownSender = appContext.getString(com.afsh.commons.R.string.unknown))
                ?: return@goAsyncInBackground

            IncomingSmsStore(AndroidPlatform(appContext)).store(
                sms = sms,
                threadId = appContext.getThreadId(sms.address),
                date = System.currentTimeMillis(),
                subscriptionId = intent.getIntExtra("subscription", -1),
            )
            CodeCleanup(appContext).clearIfDue()
        }
    }

    private class AndroidPlatform(private val context: Context) : IncomingSmsStore.Platform {
        private val conversations = ConversationRepository.from(context)

        override fun insertInTelephony(sms: IncomingSms, threadId: Long, date: Long, subscriptionId: Int): Long =
            context.insertNewSMS(
                address = sms.address,
                subject = sms.subject,
                body = sms.body,
                date = date,
                read = 0,
                threadId = threadId,
                type = Telephony.Sms.MESSAGE_TYPE_INBOX,
                subscriptionId = subscriptionId,
            )

        override fun refused() {
            // A full disk, say.
            Log.e(TAG, "Couldn't store an incoming SMS in Telephony")
        }

        override fun spamReason(address: String, body: String) = IncomingSpamClassifier.silenceReason(context, address, body)

        override fun markSpam(messageId: Long, threadId: Long, reason: Int) {
            context.messagesDB.insertSpamMarker(SpamMessage(id = messageId, threadId = threadId, reason = reason))
        }

        override fun photoUri(address: String): String = SimpleContactsHelper(context).getPhotoUriFromPhoneNumber(address)

        override fun writeConversation(threadId: Long) {
            conversations.conversation(threadId)?.let { conv ->
                runCatching { conversations.insertOrUpdate(conv) }
            }
        }

        override fun senderName(address: String): String =
            context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true).use {
                context.getNameFromAddress(address, it)
            }

        override fun cacheMessage(message: Message) {
            context.messagesDB.insertOrUpdate(message)
            // Conversation write above may have refreshed before this row existed in Room.
            ConversationPreview.refresh(context, message.threadId)
        }

        override fun unarchiveIfAllowed(threadId: Long) {
            if (context.shouldUnarchive()) conversations.setArchived(threadId, false)
        }

        override fun publish(event: MessagingEvent.IncomingMessage) {
            MessagingEvents.publish(event)
        }
    }

    private companion object {
        const val TAG = "SmsReceiver"
    }
}

/** One decoded part of an incoming SMS, as the platform gives it. */
internal data class SmsPart(val address: String?, val body: String?, val pseudoSubject: String?, val status: Int)

/** An incoming SMS put together from its parts. */
internal data class IncomingSms(val address: String, val subject: String, val body: String, val status: Int)

/**
 * The SMS [parts] make, or null when none could be read. A part the platform couldn't parse comes back null;
 * storing the readable rest beats losing it all. The sender, subject and status come from the last part, and a
 * blank sender is stored under [unknownSender] rather than dropped, as the AOSP Mms app did.
 */
internal fun assembleIncomingSms(parts: List<SmsPart?>, unknownSender: String): IncomingSms? {
    val readable = parts.filterNotNull()
    val last = readable.lastOrNull() ?: return null
    return IncomingSms(
        address = last.address?.takeIf { it.isNotBlank() } ?: unknownSender,
        subject = last.pseudoSubject.orEmpty(),
        body = readable.joinToString(separator = "") { it.body.orEmpty() },
        status = last.status,
    )
}

/**
 * Stores an incoming SMS: in Telephony first, then Room's spam marker, conversation and message, then the
 * [MessagingEvent.IncomingMessage] that alerts. Telephony, Room and the app's events go through [platform].
 * Blocking: runs on a worker thread.
 */
internal class IncomingSmsStore(private val platform: Platform) {

    /** Telephony, Room, contacts and the app's events, as storing an incoming SMS needs them. Blocking. */
    interface Platform {
        /** Stores [sms] in Telephony; its id, or 0 when Telephony refused it. */
        fun insertInTelephony(sms: IncomingSms, threadId: Long, date: Long, subscriptionId: Int): Long
        /** Telephony refused the SMS. */
        fun refused()
        /** Why the SMS is silenced as spam, or null when it is not. */
        fun spamReason(address: String, body: String): Int?
        fun markSpam(messageId: Long, threadId: Long, reason: Int)
        fun photoUri(address: String): String
        /** Writes the thread's conversation row from Telephony. */
        fun writeConversation(threadId: Long)
        fun senderName(address: String): String
        /** Writes [message] to Room and refreshes its thread's preview. */
        fun cacheMessage(message: Message)
        fun unarchiveIfAllowed(threadId: Long)
        fun publish(event: MessagingEvent.IncomingMessage)
    }

    fun store(sms: IncomingSms, threadId: Long, date: Long, subscriptionId: Int) {
        // Stored first, so a lookup or write below that fails can't lose the message.
        val messageId = platform.insertInTelephony(sms, threadId, date, subscriptionId)
        if (messageId == 0L) {
            // A Room row or an alert would point at nothing.
            platform.refused()
            return
        }

        val spamReason = platform.spamReason(sms.address, sms.body)
        // Marked before the conversation row is written, so a spam-only thread never shows in the inbox.
        if (spamReason != null) platform.markSpam(messageId, threadId, spamReason)

        val photoUri = platform.photoUri(sms.address)
        platform.writeConversation(threadId)
        val senderName = platform.senderName(sms.address)

        val participant = SimpleContact(
            rawId = 0,
            contactId = 0,
            name = senderName,
            photoUri = photoUri,
            phoneNumbers = arrayListOf(PhoneNumber(value = sms.address, type = 0, label = "", normalizedNumber = sms.address)),
            birthdays = ArrayList(),
            anniversaries = ArrayList()
        )
        platform.cacheMessage(
            Message(
                id = messageId,
                body = sms.body,
                type = Telephony.Sms.MESSAGE_TYPE_INBOX,
                status = sms.status,
                participants = arrayListOf(participant),
                date = (date / 1000).toInt(),
                read = false,
                threadId = threadId,
                isMMS = false,
                attachment = null,
                senderPhoneNumber = sms.address,
                senderName = senderName,
                senderPhotoUri = photoUri,
                subscriptionId = subscriptionId
            )
        )
        platform.unarchiveIfAllowed(threadId)

        // Room already has this thread; MessagingEvent.IncomingMessage never triggers a full reconcile.
        platform.publish(
            MessagingEvent.IncomingMessage(
                threadId = threadId,
                messageId = messageId,
                isMms = false,
                isSpam = spamReason != null,
                address = sms.address,
                senderName = senderName,
                body = sms.body,
                photoUri = photoUri,
                subscriptionId = subscriptionId,
            )
        )
    }
}
