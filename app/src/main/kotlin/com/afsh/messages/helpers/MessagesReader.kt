package com.afsh.messages.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.util.Base64
import com.afsh.commons.extensions.getIntValue
import com.afsh.commons.extensions.getLongValue
import com.afsh.commons.extensions.getStringValue
import com.afsh.commons.extensions.getStringValueOrNull
import com.afsh.commons.extensions.queryCursor
import com.afsh.commons.helpers.isQPlus
import com.afsh.commons.helpers.isRPlus
import com.afsh.messages.models.MessagesBackup
import com.afsh.messages.models.MmsAddress
import com.afsh.messages.models.MmsBackup
import com.afsh.messages.models.MmsPart
import com.afsh.messages.models.SmsBackup
import java.io.IOException
import java.io.InputStream

class MessagesReader(private val context: Context) {

    fun getMessagesToExport(
        getSms: Boolean, getMms: Boolean, callback: (messages: List<MessagesBackup>) -> Unit
    ) {
        val result = ArrayList<MessagesBackup>()
        forEachMessageToExport(getSms, getMms) { result.add(it) }
        callback(result)
    }

    /** Streams SMS and MMS backup rows one at a time (drafts excluded) so large histories do not OOM. */
    fun forEachMessageToExport(getSms: Boolean, getMms: Boolean, onMessage: (MessagesBackup) -> Unit) {
        if (getSms) forEachSmsMessage(onMessage)
        if (getMms) forEachMmsMessage(onMessage)
    }

    private fun forEachSmsMessage(onMessage: (SmsBackup) -> Unit) {
        val projection = arrayOf(
            Sms.SUBSCRIPTION_ID,
            Sms.ADDRESS,
            Sms.BODY,
            Sms.DATE,
            Sms.DATE_SENT,
            Sms.LOCKED,
            Sms.PROTOCOL,
            Sms.READ,
            Sms.STATUS,
            Sms.TYPE,
            Sms.SERVICE_CENTER
        )

        val selection = "${Sms.TYPE} != ?"
        context.queryCursor(
            uri = Sms.CONTENT_URI,
            projection = projection,
            selection = selection,
            selectionArgs = arrayOf(Sms.MESSAGE_TYPE_DRAFT.toString())
        ) { cursor ->
            onMessage(
                SmsBackup(
                    subscriptionId = cursor.getLongValue(Sms.SUBSCRIPTION_ID),
                    address = cursor.getStringValueOrNull(Sms.ADDRESS).orEmpty(),
                    body = cursor.getStringValueOrNull(Sms.BODY),
                    date = cursor.getLongValue(Sms.DATE),
                    dateSent = cursor.getLongValue(Sms.DATE_SENT),
                    locked = cursor.getIntValue(Sms.LOCKED),
                    protocol = cursor.getStringValueOrNull(Sms.PROTOCOL),
                    read = cursor.getIntValue(Sms.READ),
                    status = cursor.getIntValue(Sms.STATUS),
                    type = cursor.getIntValue(Sms.TYPE),
                    serviceCenter = cursor.getStringValueOrNull(Sms.SERVICE_CENTER)
                )
            )
        }
    }

    private fun forEachMmsMessage(
        onMessage: (MmsBackup) -> Unit,
        includeTextOnlyAttachment: Boolean = false
    ) {
        val projection = arrayOf(
            Mms._ID,
            Mms.CREATOR,
            Mms.CONTENT_TYPE,
            Mms.DELIVERY_REPORT,
            Mms.DATE,
            Mms.DATE_SENT,
            Mms.LOCKED,
            Mms.MESSAGE_TYPE,
            Mms.MESSAGE_BOX,
            Mms.READ,
            Mms.READ_REPORT,
            Mms.SEEN,
            Mms.TEXT_ONLY,
            Mms.STATUS,
            Mms.SUBJECT,
            Mms.SUBJECT_CHARSET,
            Mms.SUBSCRIPTION_ID,
            Mms.TRANSACTION_ID
        )
        val selection = if (includeTextOnlyAttachment) {
            "${Mms.MESSAGE_BOX} != ? AND ${Mms.TEXT_ONLY} = ?"
        } else {
            "${Mms.MESSAGE_BOX} != ?"
        }
        val selectionArgs = if (includeTextOnlyAttachment) {
            arrayOf(Mms.MESSAGE_BOX_DRAFTS.toString(), "1")
        } else {
            arrayOf(Mms.MESSAGE_BOX_DRAFTS.toString())
        }

        context.queryCursor(Mms.CONTENT_URI, projection, selection, selectionArgs) { cursor ->
            val mmsId = cursor.getLongValue(Mms._ID)
            val parts = getParts(mmsId)
            val addresses = getMmsAddresses(mmsId)
            onMessage(
                MmsBackup(
                    creator = cursor.getStringValueOrNull(Mms.CREATOR),
                    contentType = cursor.getStringValueOrNull(Mms.CONTENT_TYPE),
                    deliveryReport = cursor.getIntValue(Mms.DELIVERY_REPORT),
                    date = cursor.getLongValue(Mms.DATE),
                    dateSent = cursor.getLongValue(Mms.DATE_SENT),
                    locked = cursor.getIntValue(Mms.LOCKED),
                    messageType = cursor.getIntValue(Mms.MESSAGE_TYPE),
                    messageBox = cursor.getIntValue(Mms.MESSAGE_BOX),
                    read = cursor.getIntValue(Mms.READ),
                    readReport = cursor.getIntValue(Mms.READ_REPORT),
                    seen = cursor.getIntValue(Mms.SEEN),
                    textOnly = cursor.getIntValue(Mms.TEXT_ONLY),
                    status = cursor.getStringValueOrNull(Mms.STATUS),
                    subject = cursor.getStringValueOrNull(Mms.SUBJECT),
                    subjectCharSet = cursor.getStringValueOrNull(Mms.SUBJECT_CHARSET),
                    subscriptionId = cursor.getLongValue(Mms.SUBSCRIPTION_ID),
                    transactionId = cursor.getStringValueOrNull(Mms.TRANSACTION_ID),
                    addresses = addresses,
                    parts = parts
                )
            )
        }
    }

    @SuppressLint("NewApi")
    private fun getParts(mmsId: Long): List<MmsPart> {
        val parts = mutableListOf<MmsPart>()
        val uri = if (isQPlus()) Mms.Part.CONTENT_URI else Uri.parse("content://mms/part")
        val projection = arrayOf(
            Mms.Part._ID,
            Mms.Part.CONTENT_DISPOSITION,
            Mms.Part.CHARSET,
            Mms.Part.CONTENT_ID,
            Mms.Part.CONTENT_LOCATION,
            Mms.Part.CONTENT_TYPE,
            Mms.Part.CT_START,
            Mms.Part.CT_TYPE,
            Mms.Part.FILENAME,
            Mms.Part.NAME,
            Mms.Part.SEQ,
            Mms.Part.TEXT
        )

        val selection = "${Mms.Part.MSG_ID} = ?"
        val selectionArgs = arrayOf(mmsId.toString())
        context.queryCursor(uri, projection, selection, selectionArgs) { cursor ->
            val partId = cursor.getLongValue(Mms.Part._ID)
            val contentDisposition = cursor.getStringValueOrNull(Mms.Part.CONTENT_DISPOSITION)
            val charset = cursor.getStringValueOrNull(Mms.Part.CHARSET)
            val contentId = cursor.getStringValueOrNull(Mms.Part.CONTENT_ID)
            val contentLocation = cursor.getStringValueOrNull(Mms.Part.CONTENT_LOCATION)
            val contentType = cursor.getStringValueOrNull(Mms.Part.CONTENT_TYPE).orEmpty()
            val ctStart = cursor.getStringValueOrNull(Mms.Part.CT_START)
            val ctType = cursor.getStringValueOrNull(Mms.Part.CT_TYPE)
            val filename = cursor.getStringValueOrNull(Mms.Part.FILENAME)
            val name = cursor.getStringValueOrNull(Mms.Part.NAME)
            val sequenceOrder = cursor.getIntValue(Mms.Part.SEQ)
            val text = cursor.getStringValueOrNull(Mms.Part.TEXT)
            val data = when {
                contentType.startsWith("text/") -> {
                    usePart(partId) { stream ->
                        stream.readBytes().toString(Charsets.UTF_8)
                    }
                }

                else -> {
                    usePart(partId) { stream ->
                        Base64.encodeToString(stream.readBytes(), Base64.DEFAULT)
                    }
                }
            }
            parts.add(
                MmsPart(
                    contentDisposition = contentDisposition,
                    charset = charset,
                    contentId = contentId,
                    contentLocation = contentLocation,
                    contentType = contentType,
                    ctStart = ctStart,
                    ctType = ctType,
                    filename = filename,
                    name = name,
                    sequenceOrder = sequenceOrder,
                    text = text,
                    data = data
                )
            )
        }
        return parts
    }

    @SuppressLint("NewApi")
    private fun usePart(partId: Long, block: (InputStream) -> String): String {
        val partUri = if (isQPlus()) {
            Mms.Part.CONTENT_URI.buildUpon().appendPath(partId.toString()).build()
        } else {
            Uri.parse("content://mms/part/$partId")
        }

        try {
            val stream = context.contentResolver.openInputStream(partUri) ?: return ""
            stream.use {
                return block(stream)
            }
        } catch (e: IOException) {
            return ""
        }
    }

    @SuppressLint("NewApi")
    private fun getMmsAddresses(messageId: Long): List<MmsAddress> {
        val addresses = mutableListOf<MmsAddress>()
        val uri = if (isRPlus()) {
            Mms.Addr.getAddrUriForMessage(messageId.toString())
        } else {
            Uri.parse("content://mms/$messageId/addr")
        }

        val projection = arrayOf(Mms.Addr.ADDRESS, Mms.Addr.TYPE, Mms.Addr.CHARSET)
        val selection = "${Mms.Addr.MSG_ID}= ?"
        val selectionArgs = arrayOf(messageId.toString())
        context.queryCursor(uri, projection, selection, selectionArgs) { cursor ->
            val address = cursor.getStringValueOrNull(Mms.Addr.ADDRESS).orEmpty()
            val type = cursor.getIntValue(Mms.Addr.TYPE)
            val charset = cursor.getIntValue(Mms.Addr.CHARSET)
            addresses.add(MmsAddress(address, type, charset))
        }
        return addresses
    }
}
