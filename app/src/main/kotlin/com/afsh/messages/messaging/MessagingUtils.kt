package com.afsh.messages.messaging

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import android.telephony.SmsMessage
import com.klinker.android.send_message.Message
import com.klinker.android.send_message.Settings
import com.klinker.android.send_message.Transaction
import com.afsh.commons.extensions.showErrorToast
import com.afsh.messages.R
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.extensions.isPlainTextMimeType
import com.afsh.messages.extensions.smsSender
import com.afsh.messages.helpers.TelephonyReader
import com.afsh.messages.messaging.SmsException.Companion.ERROR_PERSISTING_MESSAGE
import com.afsh.messages.messaging.SmsException.Companion.ERROR_SENDING_MESSAGE
import com.afsh.messages.models.Attachment
import com.afsh.messages.receivers.MmsSentReceiver
import com.afsh.messages.receivers.SendStatusReceiver
import java.io.ByteArrayOutputStream
import java.io.IOException

class MessagingUtils(val context: Context) {

    /**
     * Insert an SMS to the given URI with thread_id specified.
     */
    private fun insertSmsMessage(
        subId: Int,
        dest: String,
        text: String,
        timestamp: Long,
        threadId: Long,
        status: Int = Sms.STATUS_NONE,
        type: Int = Sms.MESSAGE_TYPE_OUTBOX,
        messageId: Long? = null
    ): Uri {
        val response: Uri?
        val values = ContentValues().apply {
            put(Sms.ADDRESS, dest)
            put(Sms.DATE, timestamp)
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
            put(Sms.BODY, text)

            // insert subscription id only if it is a valid one.
            if (subId != Settings.DEFAULT_SUBSCRIPTION_ID) {
                put(Sms.SUBSCRIPTION_ID, subId)
            }

            if (status != Sms.STATUS_NONE) {
                put(Sms.STATUS, status)
            }
            if (type != Sms.MESSAGE_TYPE_ALL) {
                put(Sms.TYPE, type)
            }
            if (threadId != -1L) {
                put(Sms.THREAD_ID, threadId)
            }
        }

        try {
            if (messageId != null) {
                val selection = "${Sms._ID} = ?"
                val selectionArgs = arrayOf(messageId.toString())
                val count = context.contentResolver.update(
                    Sms.CONTENT_URI, values, selection, selectionArgs
                )
                response = if (count > 0) {
                    Uri.parse("${Sms.CONTENT_URI}/${messageId}")
                } else {
                    null
                }
            } else {
                response = context.contentResolver.insert(Sms.CONTENT_URI, values)
            }
        } catch (e: Exception) {
            throw SmsException(ERROR_PERSISTING_MESSAGE, e)
        }
        return response ?: throw SmsException(ERROR_PERSISTING_MESSAGE)
    }

    /**
     * Send an SMS message given [text] and [addresses]. A [SmsException] is thrown in case any errors occur,
     * wrapped in a [StoredSendException] when every recipient's copy is in Telephony.
     */
    fun sendSmsMessage(
        text: String,
        addresses: Set<String>,
        subId: Int,
        requireDeliveryReport: Boolean,
        messageId: Long? = null
    ) {
        // Reusing the failed row only works for one recipient. With several, every insert below
        // overwrote that same row, so the message ended up readdressed to the last recipient.
        val resentMessageId = messageId.takeIf { addresses.size == 1 }
        val broadcastTimestamp = System.currentTimeMillis()
        var anySent = false
        try {
            addresses.forEachIndexed { index, address ->
                val threadId = context.getThreadId(address)
                val messageUri = insertSmsMessage(
                    subId = subId, dest = address, text = text,
                    timestamp = System.currentTimeMillis(), threadId = threadId,
                    messageId = resentMessageId
                )
                try {
                    context.smsSender.sendMessage(
                        subId = subId, destination = address, body = text, serviceCenter = null,
                        requireDeliveryReport = requireDeliveryReport, messageUri = messageUri
                    )
                    anySent = true
                } catch (e: Exception) {
                    updateSmsMessageSendingStatus(messageUri, Sms.Outbox.MESSAGE_TYPE_FAILED)
                    // The recipients after this one get no copy, so only the last one leaves the whole message in Telephony.
                    throw if (index == addresses.size - 1) StoredSendException(e) else e
                }
            }
        } finally {
            if (addresses.size > 1 && anySent) {
                // insert a dummy message for this thread if it is a group message
                val broadCastThreadId = context.getThreadId(addresses.toSet())
                val mergedAddresses = addresses.joinToString(ADDRESS_SEPARATOR)
                insertSmsMessage(
                    subId = subId, dest = mergedAddresses, text = text,
                    timestamp = broadcastTimestamp, threadId = broadCastThreadId,
                    status = Sms.Sent.STATUS_COMPLETE, type = Sms.Sent.MESSAGE_TYPE_SENT
                )
            }
        }
    }

    fun updateSmsMessageSendingStatus(messageUri: Uri?, type: Int) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(Sms.Outbox.TYPE, type)
        }

        try {
            if (messageUri != null) {
                resolver.update(messageUri, values, null, null)
            } else {
                // mark latest sms as sent, need to check if this is still necessary (or reliable)
                // as this was taken from android-smsmms. The messageUri shouldn't be null anyway
                val cursor = resolver.query(
                    Sms.Outbox.CONTENT_URI,
                    arrayOf(Sms.Outbox._ID),
                    null,
                    null,
                    "${Sms.Outbox.DATE} DESC",
                )
                cursor?.use {
                    if (cursor.moveToFirst()) {
                        val idIndex = cursor.getColumnIndex(Sms.Outbox._ID)
                        val id = if (idIndex >= 0 && !cursor.isNull(idIndex)) cursor.getString(idIndex) else null
                        if (id != null) {
                            val selection = "${Sms._ID} = ?"
                            val selectionArgs = arrayOf(id)
                            resolver.update(Sms.Outbox.CONTENT_URI, values, selection, selectionArgs)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            context.showErrorToast(e)
        }
    }

    /**
     * Records one part's send report on SMS [messageUri] and returns the type the row has now (see
     * [smsTypeAfterPartReport]). Reports for one message must not run at the same time: the caller serializes them.
     */
    fun recordSmsPartReport(messageUri: Uri?, partSent: Boolean): Int {
        val storedType = messageUri?.lastPathSegment?.toLongOrNull()?.let { TelephonyReader(context).getSmsType(it) }
        return smsTypeAfterPartReport(storedType, partSent).also { updateSmsMessageSendingStatus(messageUri, it) }
    }

    fun getSmsMessageFromDeliveryReport(intent: Intent): SmsMessage? {
        val pdu = intent.getByteArrayExtra("pdu")
        val format = intent.getStringExtra("format")
        return SmsMessage.createFromPdu(pdu, format)
    }

    @Deprecated("TODO: Move/rewrite MMS code into the app.")
    fun sendMmsMessage(
        text: String,
        addresses: List<String>,
        attachment: Attachment?,
        settings: Settings,
        messageId: Long? = null
    ) {
        val transaction = Transaction(context, settings)
        val message = Message(text, addresses.toTypedArray())

        if (attachment != null) {
            val bytes = readAttachmentBytes(attachment.getUri())
            val mimeType = if (attachment.mimetype.isPlainTextMimeType()) {
                "application/txt"
            } else {
                attachment.mimetype
            }
            val name = attachment.filename
            message.addMedia(bytes, mimeType, name, name)
        }

        val mmsSentIntent = Intent(context, MmsSentReceiver::class.java)
        if (messageId != null) {
            mmsSentIntent.putExtra(MmsSentReceiver.EXTRA_ORIGINAL_RESENT_MESSAGE_ID, messageId)
        }
        transaction.setExplicitBroadcastForSentMms(mmsSentIntent)

        // Throws when the MMS did not go, so a caller knows; it may be in Telephony's outbox all the same.
        transaction.sendNewMessage(message)
    }

    private fun readAttachmentBytes(uri: Uri): ByteArray = try {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw SmsException(ERROR_SENDING_MESSAGE, IOException("Attachment stream is null"))
        stream.use(::copyBoundedBytes)
    } catch (e: SmsException) {
        throw e
    } catch (e: Exception) {
        throw SmsException(ERROR_SENDING_MESSAGE, e)
    }

    private fun copyBoundedBytes(input: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(ATTACHMENT_BUFFER_BYTES)
        var total = 0
        var read = input.read(buffer)
        while (read >= 0) {
            total += read
            if (total > MAX_MMS_ATTACHMENT_BYTES) {
                throw SmsException(ERROR_SENDING_MESSAGE, IOException("Attachment exceeds limit"))
            }
            out.write(buffer, 0, read)
            read = input.read(buffer)
        }
        return out.toByteArray()
    }

    /** Returns a short localized send-failure reason, or null when [resultCode] is [Activity.RESULT_OK]. */
    fun sendErrorReason(resultCode: Int, errorCode: Int): String? {
        if (resultCode == Activity.RESULT_OK) return null
        return if (errorCode != SendStatusReceiver.NO_ERROR_CODE) {
            context.getString(R.string.carrier_send_error)
        } else {
            when (resultCode) {
                SmsManager.RESULT_ERROR_NO_SERVICE -> context.getString(R.string.error_service_is_unavailable)
                SmsManager.RESULT_ERROR_RADIO_OFF -> context.getString(R.string.error_radio_turned_off)
                SmsManager.RESULT_NO_DEFAULT_SMS_APP -> context.getString(R.string.sim_card_not_available)
                else -> context.getString(R.string.unknown_error_occurred_sending_message, resultCode)
            }
        }
    }

    companion object {
        const val ADDRESS_SEPARATOR = "|"
        private const val ATTACHMENT_BUFFER_BYTES = 8 * 1024
        private const val MAX_MMS_ATTACHMENT_BYTES = 10 * 1024 * 1024
    }
}

/**
 * The type an SMS takes when one of its parts reports being sent or not. A long SMS goes as several parts,
 * each with its own report, so a part that failed leaves the whole message failed and a later part that went
 * does not mark it sent. [storedType] is the row's type before this report, null when it can't be read; a
 * resend sets the row back to outbox first, so a resent message can end sent.
 */
fun smsTypeAfterPartReport(storedType: Int?, partSent: Boolean): Int =
    if (partSent && storedType != Sms.MESSAGE_TYPE_FAILED) Sms.MESSAGE_TYPE_SENT else Sms.MESSAGE_TYPE_FAILED
