package com.afsh.messages.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.util.Base64
import com.google.android.mms.pdu_alt.PduHeaders
import com.klinker.android.send_message.Utils
import com.afsh.commons.extensions.getLongValue
import com.afsh.commons.extensions.queryCursor
import com.afsh.commons.helpers.isRPlus
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.models.MmsAddress
import com.afsh.messages.models.MmsBackup
import com.afsh.messages.models.MmsPart
import com.afsh.messages.models.SmsBackup
import java.io.IOException

private const val INSERT_ADDRESS_TOKEN = "insert-address-token"

class MessagesWriter(private val context: Context) {
    private val INVALID_ID = -1L
    private val contentResolver = context.contentResolver
    private val modifiedThreadIds = mutableSetOf<Long>()

    fun writeSmsMessage(smsBackup: SmsBackup) {
        require(smsBackup.address.isNotBlank()) { "SMS address is blank" }
        val contentValues = smsBackup.toContentValues()
        val threadId = Utils.getOrCreateThreadId(context, smsBackup.address)
        contentValues.put(Sms.THREAD_ID, threadId)
        if (!smsExist(smsBackup)) {
            modifiedThreadIds.add(threadId)
            contentResolver.insert(Sms.CONTENT_URI, contentValues)
        }
    }

    private fun smsExist(smsBackup: SmsBackup): Boolean {
        val uri = Sms.CONTENT_URI
        val projection = arrayOf(Sms._ID)
        val bodyClause = if (smsBackup.body == null) "${Sms.BODY} IS NULL" else "${Sms.BODY} = ?"
        val selection = "${Sms.DATE} = ? AND ${Sms.ADDRESS} = ? AND ${Sms.TYPE} = ? AND $bodyClause"
        val selectionArgs = if (smsBackup.body == null) {
            arrayOf(smsBackup.date.toString(), smsBackup.address, smsBackup.type.toString())
        } else {
            arrayOf(smsBackup.date.toString(), smsBackup.address, smsBackup.type.toString(), smsBackup.body)
        }

        var exists = false
        context.queryCursor(uri, projection, selection, selectionArgs) {
            exists = it.count > 0
        }
        return exists
    }

    fun writeMmsMessage(mmsBackup: MmsBackup) {
        // 1. write mms msg, get the msg_id, check if mms exists before writing
        // 2. write parts - parts depend on the msg id, check if part exist before writing, write data if it is a non-text part
        // 3. write the addresses, address depends on msg id too, check if address exist before writing
        val contentValues = mmsBackup.toContentValues()
        val threadId = getMmsThreadId(mmsBackup)
        if (threadId != INVALID_ID) {
            contentValues.put(Mms.THREAD_ID, threadId)
            if (!mmsExist(mmsBackup, threadId)) {
                modifiedThreadIds.add(threadId)
                contentResolver.insert(Mms.CONTENT_URI, contentValues)
            }
            val messageId = getMmsId(mmsBackup, threadId)
            if (messageId != INVALID_ID) {
                mmsBackup.parts.forEach { writeMmsPart(it, messageId) }
                mmsBackup.addresses.forEach { writeMmsAddress(it, messageId) }
            }
        }
    }

    private fun getMmsThreadId(mmsBackup: MmsBackup): Long {
        val recipients = mmsThreadAddresses(mmsBackup.messageBox, mmsBackup.addresses)
        if (recipients.isEmpty()) return INVALID_ID
        val threadId = context.getThreadId(recipients)
        return if (threadId == 0L) INVALID_ID else threadId
    }

    private fun getMmsId(mmsBackup: MmsBackup, threadId: Long): Long {
        val uri = Mms.CONTENT_URI
        val projection = arrayOf(Mms._ID)
        val selection = "${Mms.DATE} = ? AND ${Mms.DATE_SENT} = ? AND ${Mms.THREAD_ID} = ? AND ${Mms.MESSAGE_BOX} = ?"
        val selectionArgs = arrayOf(
            mmsBackup.date.toString(),
            mmsBackup.dateSent.toString(),
            threadId.toString(),
            mmsBackup.messageBox.toString()
        )
        var id = INVALID_ID
        context.queryCursor(uri, projection, selection, selectionArgs) {
            id = it.getLongValue(Mms._ID)
        }

        return id
    }

    private fun mmsExist(mmsBackup: MmsBackup, threadId: Long): Boolean {
        return getMmsId(mmsBackup, threadId) != INVALID_ID
    }

    @SuppressLint("NewApi")
    private fun mmsAddressExist(mmsAddress: MmsAddress, messageId: Long): Boolean {
        val addressUri = if (isRPlus()) {
            Mms.Addr.getAddrUriForMessage(messageId.toString())
        } else {
            Uri.parse("content://mms/$messageId/addr")
        }

        val projection = arrayOf(Mms.Addr._ID)
        val selection = "${Mms.Addr.TYPE} = ? AND ${Mms.Addr.ADDRESS} = ? AND ${Mms.Addr.MSG_ID} = ?"
        val selectionArgs = arrayOf(
            mmsAddress.type.toString(),
            mmsAddress.address,
            messageId.toString()
        )
        var exists = false
        context.queryCursor(addressUri, projection, selection, selectionArgs) {
            exists = it.count > 0
        }
        return exists
    }

    @SuppressLint("NewApi")
    private fun writeMmsAddress(mmsAddress: MmsAddress, messageId: Long) {
        if (!mmsAddressExist(mmsAddress, messageId)) {
            val addressUri = if (isRPlus()) {
                Mms.Addr.getAddrUriForMessage(messageId.toString())
            } else {
                Uri.parse("content://mms/$messageId/addr")
            }

            val contentValues = mmsAddress.toContentValues()
            contentValues.put(Mms.Addr.MSG_ID, messageId)
            contentResolver.insert(addressUri, contentValues)
        }
    }

    @SuppressLint("NewApi")
    private fun writeMmsPart(mmsPart: MmsPart, messageId: Long) {
        if (!mmsPartExist(mmsPart, messageId)) {
            val uri = Uri.parse("content://mms/${messageId}/part")
            val contentValues = mmsPart.toContentValues()
            contentValues.put(Mms.Part.MSG_ID, messageId)
            val partUri = requireIo(contentResolver.insert(uri, contentValues)) {
                "Failed to insert MMS part for message $messageId"
            }
            if (mmsPart.isNonText()) {
                val data = requireIo(mmsPart.data) { "Missing data for non-text MMS part" }
                val output = requireIo(contentResolver.openOutputStream(partUri)) {
                    "Cannot open output stream for MMS part $partUri"
                }
                output.use { stream ->
                    val arr = Base64.decode(data, Base64.DEFAULT)
                    stream.write(arr)
                }
            }
        }
    }

    private fun <T> requireIo(value: T?, message: () -> String): T = value ?: throw IOException(message())

    @SuppressLint("NewApi")
    private fun mmsPartExist(mmsPart: MmsPart, messageId: Long): Boolean {
        val uri = Uri.parse("content://mms/${messageId}/part")
        val projection = arrayOf(Mms.Part._ID)
        val args = ArrayList<String>()
        val locationClause = nullableEqualsClause(Mms.Part.CONTENT_LOCATION, mmsPart.contentLocation, args)
        args += mmsPart.contentType
        args += messageId.toString()
        val contentIdClause = nullableEqualsClause(Mms.Part.CONTENT_ID, mmsPart.contentId, args)
        val selection =
            "$locationClause AND ${Mms.Part.CONTENT_TYPE} = ? AND ${Mms.Part.MSG_ID} = ? AND $contentIdClause"

        var exists = false
        context.queryCursor(uri, projection, selection, args.toTypedArray()) {
            exists = it.count > 0
        }
        return exists
    }

    private fun nullableEqualsClause(column: String, value: String?, args: MutableList<String>): String =
        if (value == null) {
            "$column IS NULL"
        } else {
            args += value
            "$column = ?"
        }

    /** Fixes the timestamps of all conversations modified by previous writes. */
    fun fixConversationDates() {
        // This method should be called after messages are written, to set the correct conversation
        // timestamps.
        //
        // It is necessary because when we insert a message, Android's Telephony provider sets the
        // conversation date to the current time rather than the time of the message that was
        // inserted. Source code reference:
        // https://android.googlesource.com/platform/packages/providers/TelephonyProvider/+/android14-release/src/com/android/providers/telephony/MmsSmsDatabaseHelper.java#134
        ConversationRepository.from(context).refreshFromTelephony(modifiedThreadIds)
    }
}

/**
 * Participant set for an MMS thread: keeps every participant of a group MMS while avoiding
 * turning a 1:1 inbox MMS into a group by including the user's own TO address.
 */
internal fun mmsThreadAddresses(messageBox: Int, addresses: List<MmsAddress>): Set<String> {
    val clean = addresses.filter { it.address.isNotBlank() && it.address != INSERT_ADDRESS_TOKEN }
    val recipientCount = clean.count { it.type == PduHeaders.TO || it.type == PduHeaders.CC }
    val selected = when {
        recipientCount > 1 -> clean.filter {
            it.type == PduHeaders.FROM || it.type == PduHeaders.TO || it.type == PduHeaders.CC
        }
        messageBox == Mms.MESSAGE_BOX_INBOX -> clean.filter { it.type == PduHeaders.FROM }
        else -> clean.filter { it.type == PduHeaders.TO || it.type == PduHeaders.CC }
    }
    val chosen = selected.ifEmpty { clean }
    return chosen.mapTo(LinkedHashSet()) { it.address }
}
