package com.afsh.messages.receivers

import com.afsh.messages.helpers.ConversationRepository
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Sms
import com.afsh.commons.extensions.getMyContactsCursor
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.extensions.getNameFromAddress
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.extensions.messagingUtils
import com.afsh.messages.helpers.ConversationSync
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.TelephonyReader
import com.afsh.messages.messaging.smsTypeAfterPartReport

/**
 * Handles updating databases and publishing send outcomes when an SMS message is sent or fails. A long SMS
 * reports once per part, possibly on several threads at once; each step reads the type the last report left
 * and writes after it under [reportLock], so a failed part keeps the message failed in Telephony and in Room.
 */
class SmsStatusSentReceiver : SendStatusReceiver() {

    override fun updateAndroidDatabase(context: Context, intent: Intent, receiverResultCode: Int) {
        val messageUri: Uri? = intent.data
        synchronized(reportLock) {
            context.messagingUtils.recordSmsPartReport(messageUri, partSent = receiverResultCode == Activity.RESULT_OK)
        }
    }

    override fun updateAppDatabase(context: Context, intent: Intent, receiverResultCode: Int) {
        val messageUri = intent.data ?: return
        val messageId = messageUri.lastPathSegment?.toLongOrNull() ?: 0L
        val errorCode = intent.getIntExtra(EXTRA_ERROR_CODE, NO_ERROR_CODE)
        val partSent = receiverResultCode == Activity.RESULT_OK

        ensureBackgroundThread {
            val telephony = TelephonyReader(context)
            val (type, copied) = synchronized(reportLock) {
                // Telephony's type was decided from every part reported so far; Room takes the same one.
                val type = telephony.getSmsType(messageId) ?: smsTypeAfterPartReport(storedType = null, partSent)
                // SMS sent outside the chat (call-reject replies from HeadlessSmsSendService) never reached
                // Room, so updateType changes no row: copy the row from Telephony instead. Then sync the
                // thread so the inbox snippet, date and unread count don't wait for a full reconcile.
                val copied = if (context.messagesDB.updateType(messageId, isMms = false, type = type) == 0) {
                    telephony.getSms(messageId)?.also { context.messagesDB.insertOrUpdate(it.copy(type = type)) }
                } else {
                    null
                }
                type to copied
            }

            // Read only when the thread id or the failure notice needs it; a copied row already has it.
            val address by lazy { copied?.senderPhoneNumber ?: telephony.getSmsAddress(messageId) }
            val threadId = ConversationRepository.from(context).smsThreadId(messageId) ?: context.getThreadId(address)
            ConversationSync.syncThread(context, threadId)

            if (type == Sms.MESSAGE_TYPE_SENT) {
                MessagingEvents.publish(
                    MessagingEvent.MessageSent(
                        threadId = threadId,
                        messageId = messageId,
                        isMms = false,
                    )
                )
            } else if (!partSent) {
                // A part that went in a message another part failed publishes nothing: the failed part told the person.
                val recipientName = context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true).use {
                    context.getNameFromAddress(address, it)
                }
                val reason = context.messagingUtils.sendErrorReason(receiverResultCode, errorCode).orEmpty()
                MessagingEvents.publish(
                    MessagingEvent.SendFailed(
                        threadId = threadId,
                        messageId = messageId,
                        isMms = false,
                        recipientName = recipientName,
                        reason = reason,
                    )
                )
            }
        }
    }

    private companion object {
        val reportLock = Any()
    }
}
