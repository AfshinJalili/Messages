package com.afsh.messages.receivers

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.afsh.commons.extensions.showErrorToast
import com.afsh.commons.extensions.toast
import com.afsh.messages.extensions.*
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.ParticipantResolver
import com.afsh.messages.helpers.REPLY
import com.afsh.messages.helpers.TelephonyReader
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_NUMBER
import com.afsh.messages.messaging.sendMessageCompat
import com.afsh.messages.models.Message

/** A message notification's inline reply: sends it to everyone in the thread, as the thread screen would. */
class DirectReplyReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val sender = intent.getStringExtra(THREAD_NUMBER)
        val threadId = intent.getLongExtra(THREAD_ID, 0L)
        var body = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY)?.toString() ?: return

        body = body.removeDiacriticsIfNeeded(context.config.useSimpleCharacters)

        goAsyncInBackground {
            // A group thread's notification names only the sender: the reply goes to the whole thread,
            // and sendMessage picks SMS or group MMS from its settings, as for the thread screen.
            val recipients = replyRecipients(context.getThreadParticipants(threadId, null).getAddresses(), sender)
            val sent = if (recipients.isEmpty()) {
                Log.w(TAG, "No recipients for an inline reply in thread $threadId")
                context.toast(com.afsh.commons.R.string.unknown_error_occurred)
                null
            } else {
                send(context, body, recipients)
            }

            // Replying reads the thread. The ReadStateChanged this publishes clears the notification,
            // which also ends the reply's spinner, whether or not the thread is muted or open.
            ConversationRepository.from(context).markThreadRead(threadId)
            sent?.let {
                MessagingEvents.publish(MessagingEvent.MessageSent(threadId = it.threadId, messageId = it.id, isMms = it.isMMS))
            }
        }
    }

    /** Sends [body] to [recipients] and returns the stored message, or null when it is not on the device. */
    @SuppressLint("MissingPermission")
    private fun send(context: Context, body: String, recipients: List<String>): Message? {
        // The SIM the thread screen would start on; the remembered one is a subscription id, not a list position.
        val recent = TelephonyReader(context).getMessages(
            threadId = context.getThreadId(recipients.toSet()), includeScheduledMessages = false, limit = SIM_LOOK_BACK,
        )
        val subscriptionId = ParticipantResolver.from(context).sendSubscriptionId(recipients, recent)

        return try {
            context.sendMessageCompat(body, recipients, subscriptionId, emptyList())
            // Read the reply back from the thread it went to; the newest message of the notification's
            // thread may be the incoming one, or an older reply when this one was not stored.
            val sentThreadId = context.getThreadId(recipients.toSet())
            TelephonyReader(context).getMessages(
                threadId = sentThreadId, includeScheduledMessages = false, limit = READ_BACK_LIMIT,
            ).let { sentReply(it, body) }?.also { sent ->
                context.messagesDB.insertOrUpdate(sent)
                ConversationRepository.from(context).refreshFromTelephony(listOf(sent.threadId))
            }
        } catch (e: Exception) {
            context.showErrorToast(e)
            null
        }
    }

    companion object {
        private const val TAG = "DirectReplyReceiver"

        /** Newest messages read back to find the reply: a message may arrive while it sends. */
        private const val READ_BACK_LIMIT = 5

        /** Newest messages read to find the SIM the conversation comes in on. */
        private const val SIM_LOOK_BACK = 20

        /** Who an inline reply goes to: everyone in the thread, else the notification's sender. Empty when neither is known. */
        internal fun replyRecipients(threadAddresses: List<String>, notificationSender: String?): List<String> =
            threadAddresses.ifEmpty { listOfNotNull(notificationSender) }

        /** The reply [body] among the thread's [newest] messages, oldest first: the newest outgoing one with that text. */
        internal fun sentReply(newest: List<Message>, body: String): Message? =
            newest.lastOrNull { !it.isReceivedMessage() && it.body == body }
    }
}
