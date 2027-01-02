package com.afsh.messages.receivers

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.Telephony.Sms
import android.util.Log
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.extensions.messagingUtils
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents

/** Handles updating databases and publishing delivery updates when a sent SMS message is delivered. */
class SmsStatusDeliveredReceiver : SendStatusReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        goAsyncInBackground {
            val messageUri = intent.data ?: return@goAsyncInBackground
            val status = parseDeliveryStatus(appContext, intent) ?: return@goAsyncInBackground
            if (!updateSmsStatusAndDateSent(appContext, messageUri, status, System.currentTimeMillis())) {
                return@goAsyncInBackground
            }
            val messageId = messageUri.lastPathSegment?.toLongOrNull() ?: return@goAsyncInBackground
            if (status != Sms.Sent.STATUS_NONE) {
                appContext.messagesDB.updateStatus(messageId, isMms = false, status = status)
            }
            val threadId = ConversationRepository.from(appContext).smsThreadId(messageId)
            MessagingEvents.publish(MessagingEvent.DeliveryUpdated(threadId = threadId, messageId = messageId))
        }
    }

    // Handled together in onReceive so delivery status stays local instead of in a mutable receiver field.
    override fun updateAndroidDatabase(context: Context, intent: Intent, receiverResultCode: Int) = Unit

    override fun updateAppDatabase(context: Context, intent: Intent, receiverResultCode: Int) = Unit

    private fun parseDeliveryStatus(context: Context, intent: Intent): Int? {
        val smsMessage = context.messagingUtils.getSmsMessageFromDeliveryReport(intent) ?: return null
        return try {
            val format = intent.getStringExtra("format")
            val rawStatus = smsMessage.status
            // Simple matching up CDMA status with GSM status.
            if ("3gpp2" == format) mapCdmaStatus(rawStatus) else rawStatus
        } catch (_: NullPointerException) {
            // Sometimes, SmsMessage.mWrappedSmsMessage is null causing NPE when we access
            // the methods on it although the SmsMessage itself is not null.
            null
        }
    }

    private fun mapCdmaStatus(rawStatus: Int): Int {
        val errorClass = rawStatus shr 24 and 0x03
        val statusCode = rawStatus shr 16 and 0x3f
        return when (errorClass) {
            0 -> if (statusCode == 0x02 /*STATUS_DELIVERED*/) Sms.STATUS_COMPLETE else Sms.STATUS_PENDING
            2 -> Sms.STATUS_PENDING // Status 2 is STATUS_PENDING per GSM 03.40 specification
            3 -> Sms.STATUS_FAILED
            else -> Sms.STATUS_PENDING
        }
    }

    private fun updateSmsStatusAndDateSent(
        context: Context,
        messageUri: Uri,
        status: Int,
        timeSentInMillis: Long,
    ): Boolean {
        val values = ContentValues().apply {
            if (status != Sms.Sent.STATUS_NONE) {
                put(Sms.Sent.STATUS, status)
            }
            put(Sms.Sent.DATE_SENT, timeSentInMillis)
        }
        return try {
            context.contentResolver.update(messageUri, values, null, null) > 0
        } catch (e: SQLiteException) {
            Log.w(TAG, "Failed to update SMS delivery status for $messageUri", e)
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Denied updating SMS delivery status for $messageUri", e)
            false
        }
    }

    private companion object {
        const val TAG = "SmsStatusDelivered"
    }
}
