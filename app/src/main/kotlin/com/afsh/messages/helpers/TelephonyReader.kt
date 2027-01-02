package com.afsh.messages.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import android.telephony.SubscriptionManager
import androidx.core.net.toUri
import com.afsh.commons.extensions.getIntValue
import com.afsh.commons.extensions.getIntValueOr
import com.afsh.commons.extensions.getLongValue
import com.afsh.commons.extensions.getStringValueOrNull
import com.afsh.commons.extensions.queryCursor
import com.afsh.commons.helpers.isQPlus
import com.afsh.commons.models.PhoneNumber
import com.afsh.commons.models.SimpleContact
import com.afsh.messages.extensions.getNameAndPhotoFromPhoneNumber
import com.afsh.messages.extensions.getThreadParticipants
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.helpers.AttachmentUtils.parseAttachmentNames
import com.afsh.messages.messaging.MessagingUtils.Companion.ADDRESS_SEPARATOR
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.Message
import com.afsh.messages.models.MessageAttachment
import com.google.android.mms.pdu_alt.PduHeaders
import org.xmlpull.v1.XmlPullParserException

/**
 * Reads messages and thread facts straight from the Telephony provider (SMS, MMS, MMS parts and
 * addresses, the threads table). It never writes. Callers on the main thread must hop to a
 * background thread first: every read is a blocking content-provider query.
 *
 * Contact names and photos are resolved through the participant cache, and SMS from blocked
 * numbers are left out.
 */
class TelephonyReader(context: Context) {
    private val context: Context = context.applicationContext

    /**
     * The newest [limit] messages of [threadId] (SMS, MMS and, when [includeScheduledMessages],
     * scheduled ones), oldest first. [dateFrom] (seconds) pages backwards: only messages older than
     * it. With [includeAllUnread] the window grows to reach the oldest unread incoming message,
     * or [oldestLoadedDate] if that is older. SMS in [skipUnreadSmsIds] (spam, kept unread on purpose)
     * don't count as unread for that window.
     */
    fun getMessages(
        threadId: Long,
        dateFrom: Int = -1,
        includeScheduledMessages: Boolean = true,
        limit: Int = MESSAGES_LIMIT,
        includeAllUnread: Boolean = false,
        oldestLoadedDate: Int? = null,
        skipUnreadSmsIds: Collection<Long> = emptyList(),
    ): ArrayList<Message> = context.getMessages(
        threadId, dateFrom, includeScheduledMessages, limit, includeAllUnread, oldestLoadedDate, skipUnreadSmsIds,
    )

    /** MMS of [threadId] (all threads when null), in [sortOrder]; [dateFrom] keeps older ones only. */
    fun getMms(threadId: Long? = null, sortOrder: String? = null, dateFrom: Int = -1): ArrayList<Message> =
        context.getMMS(threadId, sortOrder, dateFrom)

    /** MMS [messageId] as a [Message], or null when it is missing or can't be read. */
    fun getMmsById(messageId: Long): Message? =
        context.queryMms("${Mms._ID} = ?", arrayOf(messageId.toString()), null).firstOrNull()

    /** The From address of MMS [messageId], or "" when it can't be read. */
    fun getMmsSender(messageId: Long): String = context.getMMSSender(messageId)

    /** The text and media parts of MMS [messageId]. */
    fun getMmsAttachment(messageId: Long): MessageAttachment = context.getMmsAttachment(messageId)

    /**
     * Every SMS and MMS a search may read, of [threadId] alone when not null; drafts are left out. A provider
     * that can't be read throws, so the caller doesn't take "can't tell" for "no messages".
     */
    fun searchRefs(threadId: Long?): List<MessageRef> {
        val refs = ArrayList<MessageRef>()
        val inThread = if (threadId == null) "" else " AND thread_id = $threadId"
        fun read(uri: Uri, isMms: Boolean, notDraft: String, unitsPerSecond: Long) {
            val rows = context.contentResolver.query(uri, arrayOf("_id", "date"), notDraft + inThread, null, null)
            checkNotNull(rows) { "Telephony can't be read" }.use {
                while (it.moveToNext()) {
                    refs += MessageRef(it.getLong(0), isMms, date = (it.getLong(1) / unitsPerSecond).toInt())
                }
            }
        }
        read(Sms.CONTENT_URI, isMms = false, "${Sms.TYPE} != ${Sms.MESSAGE_TYPE_DRAFT}", MILLIS_PER_SECOND)
        read(Mms.CONTENT_URI, isMms = true, "${Mms.MESSAGE_BOX} != ${Mms.MESSAGE_BOX_DRAFTS}", 1)
        return refs
    }

    /** The texts and attachment names of [refs], in any order. An SMS store that can't be read throws. */
    fun searchTexts(refs: List<MessageRef>): List<SearchableMessage> {
        val (mms, sms) = refs.partition { it.isMms }
        val texts = ArrayList<SearchableMessage>(refs.size)
        if (sms.isNotEmpty()) readSmsTexts(sms, texts)
        if (mms.isNotEmpty()) {
            context.getMmsAttachments(mms.map { it.id }, showErrors = false).values.forEach {
                texts += SearchableMessage(it.id, isMms = true, body = it.text, attachments = it.attachments)
            }
        }
        return texts
    }

    /** The messages of [refs], in any order; ones that are missing or can't be read are left out. */
    fun getMessages(refs: List<MessageRef>): List<Message> {
        val (mms, sms) = refs.partition { it.isMms }
        val messages = ArrayList<Message>(refs.size)
        if (sms.isNotEmpty()) {
            sms.map { it.id }.chunked(SQL_IN_CHUNK).forEach { ids ->
                context.queryCursor(Sms.CONTENT_URI, SMS_PROJECTION, idIn(ids)) { cursor ->
                    val senderNumber = cursor.getStringValueOrNull(Sms.ADDRESS) ?: return@queryCursor
                    messages += context.smsMessage(cursor, senderNumber)
                }
            }
        }
        if (mms.isNotEmpty()) {
            mms.map { it.id }.chunked(SQL_IN_CHUNK).forEach { ids ->
                messages += context.queryMms(idIn(ids), null, null)
            }
        }
        return messages
    }

    private fun readSmsTexts(sms: List<MessageRef>, texts: MutableList<SearchableMessage>) {
        val columns = arrayOf(Sms._ID, Sms.BODY)
        sms.map { it.id }.chunked(SQL_IN_CHUNK).forEach { ids ->
            val rows = context.contentResolver.query(Sms.CONTENT_URI, columns, idIn(ids), null, null)
            checkNotNull(rows) { "Telephony SMS can't be read" }.use {
                while (it.moveToNext()) {
                    texts += SearchableMessage(it.getLong(0), isMms = false, body = it.getString(1).orEmpty())
                }
            }
        }
    }

    private fun idIn(ids: List<Long>) = "_id IN (${ids.joinToString()})"

    /** The body of the newest SMS or MMS in [threadId], or "". */
    fun getThreadSnippet(threadId: Long): String = context.getThreadSnippet(threadId)

    /** Every Telephony thread id, oldest thread first. */
    fun threadIds(): List<Long> {
        val ids = mutableListOf<Long>()
        context.queryCursor(THREADS_URI, arrayOf(Threads._ID), null, null, "${Threads.DATE} ASC", true) { cursor ->
            ids.add(cursor.getLongValue(Threads._ID))
        }
        return ids
    }

    /**
     * SMS [messageId] as a [Message], or null when it is missing or can't be read. Unlike
     * [getMessages] it does not drop blocked senders: callers ask for one known row.
     */
    fun getSms(messageId: Long): Message? {
        var message: Message? = null
        context.queryCursor(Sms.CONTENT_URI, SMS_PROJECTION, "${Sms._ID} = ?", arrayOf(messageId.toString())) { cursor ->
            val senderNumber = cursor.getStringValueOrNull(Sms.ADDRESS) ?: return@queryCursor
            message = context.smsMessage(cursor, senderNumber)
        }
        return message
    }

    /**
     * The id of a received SMS in [threadId] whose body is exactly [body], dated
     * [fromMillis]..[untilMillis], or null when there is none. Like [getSms] it does not drop
     * blocked senders. A provider that can't be read throws, so the caller doesn't take "can't
     * tell" for "not there".
     */
    fun findReceivedSmsId(threadId: Long, body: String, fromMillis: Long, untilMillis: Long): Long? {
        val selection = "${Sms.THREAD_ID} = ? AND ${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.BODY} = ? AND " +
            "${Sms.DATE} BETWEEN ? AND ?"
        val args = arrayOf(threadId.toString(), body, fromMillis.toString(), untilMillis.toString())
        val cursor = checkNotNull(context.contentResolver.query(Sms.CONTENT_URI, arrayOf(Sms._ID), selection, args, null)) {
            "Telephony SMS can't be read"
        }
        return cursor.use { if (it.moveToFirst()) it.getLongValue(Sms._ID) else null }
    }

    /** The type of SMS [messageId], such as sent or failed, or null when it is missing or can't be read. */
    fun getSmsType(messageId: Long): Int? = try {
        context.contentResolver.query(Sms.CONTENT_URI, arrayOf(Sms.TYPE), "${Sms._ID} = ?", arrayOf(messageId.toString()), null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getIntValue(Sms.TYPE) else null }
    } catch (_: Exception) {
        null
    }

    /** The address of SMS [messageId], or "" when it can't be read. */
    fun getSmsAddress(messageId: Long): String {
        try {
            val selectionArgs = arrayOf(messageId.toString())
            context.contentResolver.query(Sms.CONTENT_URI, arrayOf(Sms.ADDRESS), "${Sms._ID} = ?", selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return cursor.getStringValueOrNull(Sms.ADDRESS).orEmpty()
                }
            }
        } catch (_: Exception) {
        }
        return ""
    }
}

private const val MILLIS_PER_SECOND = 1000L
private const val LAST_MS_IN_SECOND = 999L
private const val SQL_IN_CHUNK = 500

// Load through the oldest unread message, including read messages between unread bubbles.
private fun Context.getUnreadWindowSize(threadId: Long, oldestLoadedDate: Int?, skipSmsIds: Collection<Long>): Int {
    fun aggregate(uri: Uri, expression: String, selection: String, args: Array<String>): Long =
        contentResolver.query(uri, arrayOf(expression), selection, args, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L
        } ?: 0L
    val sources = listOf(Sms.CONTENT_URI to 1L, Mms.CONTENT_URI to 1000L)
    val oldest = sources.mapNotNull { (uri, scale) ->
        val isSms = uri == Sms.CONTENT_URI
        val box = if (isSms) Sms.TYPE else Mms.MESSAGE_BOX
        val skip = if (isSms && skipSmsIds.isNotEmpty()) " AND ${Sms._ID} NOT IN (${skipSmsIds.joinToString()})" else ""
        aggregate(uri, "MIN(date)", "thread_id=? AND read=0 AND $box=1$skip", arrayOf(threadId.toString()))
            .takeIf { it > 0 }?.times(scale)
    }.plus(listOfNotNull(oldestLoadedDate?.toLong()?.times(1000))).minOrNull() ?: return 0
    return sources.sumOf { (uri, scale) ->
        aggregate(uri, "COUNT(*)", "thread_id=? AND date>=?", arrayOf(threadId.toString(), (oldest / scale).toString()))
    }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

private fun Context.getMessages(
    threadId: Long,
    dateFrom: Int = -1,
    includeScheduledMessages: Boolean = true,
    limit: Int = MESSAGES_LIMIT,
    includeAllUnread: Boolean = false,
    oldestLoadedDate: Int? = null,
    skipUnreadSmsIds: Collection<Long> = emptyList(),
): ArrayList<Message> {
    val displayLimit =
        if (includeAllUnread) maxOf(limit, getUnreadWindowSize(threadId, oldestLoadedDate, skipUnreadSmsIds)) else limit
    val uri = Sms.CONTENT_URI

    val rangeQuery = if (dateFrom == -1) {
        ""
    } else {
        "AND ${Sms.DATE} <= ${dateFrom.toLong() * MILLIS_PER_SECOND + LAST_MS_IN_SECOND}"
    }
    val selection = "${Sms.THREAD_ID} = ? $rangeQuery"
    val selectionArgs = arrayOf(threadId.toString())
    val sortOrder = "${Sms.DATE} DESC LIMIT $displayLimit"

    // A blocked sender's history stays readable: blocking stops new messages, it does not hide old ones.
    var messages = ArrayList<Message>()
    queryCursor(uri, SMS_PROJECTION, selection, selectionArgs, sortOrder, showErrors = true) { cursor ->
        val senderNumber = cursor.getStringValueOrNull(Sms.ADDRESS) ?: return@queryCursor
        messages.add(smsMessage(cursor, senderNumber))
    }

    messages.addAll(getMMS(threadId, sortOrder, dateFrom))

    if (includeScheduledMessages) {
        try {
            val scheduledMessages = messagesDB.getScheduledThreadMessages(threadId)
            messages.addAll(scheduledMessages)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    messages = messages
        .filter { it.participants.isNotEmpty() }
        .filterNot { it.isDueBefore(System.currentTimeMillis()) }
        .sortedWith(compareBy<Message> { it.date }.thenBy { it.id })
        .takeLast(displayLimit)
        .toMutableList() as ArrayList<Message>

    return messages
}

private val SMS_PROJECTION = arrayOf(
    Sms._ID,
    Sms.BODY,
    Sms.TYPE,
    Sms.ADDRESS,
    Sms.DATE,
    Sms.READ,
    Sms.THREAD_ID,
    Sms.SUBSCRIPTION_ID,
    Sms.STATUS
)

/** One [SMS_PROJECTION] row as a [Message], with sender name and photos from the participant cache. */
private fun Context.smsMessage(cursor: Cursor, senderNumber: String): Message {
    val id = cursor.getLongValue(Sms._ID)
    val body = cursor.getStringValueOrNull(Sms.BODY).orEmpty()
    val type = cursor.getIntValue(Sms.TYPE)
    val namePhoto = getNameAndPhotoFromPhoneNumber(senderNumber)
    val senderName = namePhoto.name
    val photoUri = namePhoto.photoUri ?: ""
    val date = (cursor.getLongValue(Sms.DATE) / 1000).toInt()
    val read = cursor.getIntValue(Sms.READ) == 1
    val thread = cursor.getLongValue(Sms.THREAD_ID)
    val subscriptionId = cursor.getIntValueOr(
        key = Sms.SUBSCRIPTION_ID,
        defaultValue = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    )

    val status = cursor.getIntValue(Sms.STATUS)
    val participants = senderNumber.split(ADDRESS_SEPARATOR).map { number ->
        val phoneNumber = PhoneNumber(number, 0, "", number)
        val participantPhoto = getNameAndPhotoFromPhoneNumber(number)
        SimpleContact(
            rawId = 0,
            contactId = 0,
            name = participantPhoto.name,
            photoUri = photoUri,
            phoneNumbers = arrayListOf(phoneNumber),
            birthdays = ArrayList(),
            anniversaries = ArrayList()
        )
    }
    return Message(
        id = id,
        body = body,
        type = type,
        status = status,
        participants = ArrayList(participants),
        date = date,
        read = read,
        threadId = thread,
        isMMS = false,
        attachment = null,
        senderPhoneNumber = senderNumber,
        senderName = senderName,
        senderPhotoUri = photoUri,
        subscriptionId = subscriptionId
    )
}

// as soon as a message contains multiple recipients it counts as an MMS instead of SMS
private fun Context.getMMS(
    threadId: Long? = null,
    sortOrder: String? = null,
    dateFrom: Int = -1,
): ArrayList<Message> {
    var selection: String? = null
    var selectionArgs: Array<String>? = null

    if (threadId == null && dateFrom != -1) {
        // Should not multiply 1000 here, because date in mms's database is different from sms's.
        selection = "${Sms.DATE} <= ${dateFrom.toLong()}"
    } else if (threadId != null && dateFrom == -1) {
        selection = "${Sms.THREAD_ID} = ?"
        selectionArgs = arrayOf(threadId.toString())
    } else if (threadId != null) {
        selection = "${Sms.THREAD_ID} = ? AND ${Sms.DATE} <= ${dateFrom.toLong()}"
        selectionArgs = arrayOf(threadId.toString())
    }

    return queryMms(selection, selectionArgs, sortOrder)
}

private class RawMmsRow(
    val id: Long,
    val type: Int,
    val date: Int,
    val read: Boolean,
    val threadId: Long,
    val subscriptionId: Int,
    val status: Int,
)

/** Each MMS row matching [selection], with its parts, sender and thread participants. */
private fun Context.queryMms(selection: String?, selectionArgs: Array<String>?, sortOrder: String?): ArrayList<Message> {
    val uri = Mms.CONTENT_URI
    val projection = arrayOf(
        Mms._ID,
        Mms.DATE,
        Mms.READ,
        Mms.MESSAGE_BOX,
        Mms.THREAD_ID,
        Mms.SUBSCRIPTION_ID,
        Mms.STATUS
    )

    val rows = ArrayList<RawMmsRow>()
    queryCursor(uri, projection, selection, selectionArgs, sortOrder, showErrors = true) { cursor ->
        rows += RawMmsRow(
            id = cursor.getLongValue(Mms._ID),
            type = cursor.getIntValue(Mms.MESSAGE_BOX),
            date = cursor.getLongValue(Mms.DATE).toInt(),
            read = cursor.getIntValue(Mms.READ) == 1,
            threadId = cursor.getLongValue(Mms.THREAD_ID),
            subscriptionId = cursor.getIntValue(Mms.SUBSCRIPTION_ID),
            status = cursor.getIntValue(Mms.STATUS),
        )
    }
    if (rows.isEmpty()) return ArrayList()

    val attachmentsById = getMmsAttachments(rows.map { it.id })
    val messages = ArrayList<Message>(rows.size)
    val contactsMap = HashMap<Int, SimpleContact>()
    rows.forEach { row ->
        val participants = getThreadParticipants(row.threadId, contactsMap)
        val attachment = attachmentsById[row.id] ?: MessageAttachment(row.id, "", arrayListOf())
        val body = attachment.text
        var senderNumber = ""
        var senderName = ""
        var senderPhotoUri = ""

        if (row.type != Mms.MESSAGE_BOX_SENT && row.type != Mms.MESSAGE_BOX_FAILED) {
            senderNumber = getMMSSender(row.id)
            val namePhoto = getNameAndPhotoFromPhoneNumber(senderNumber)
            senderName = namePhoto.name
            senderPhotoUri = namePhoto.photoUri ?: ""
        }

        messages.add(
            Message(
                id = row.id,
                body = body,
                type = row.type,
                status = row.status,
                participants = participants,
                date = row.date,
                read = row.read,
                threadId = row.threadId,
                isMMS = true,
                attachment = attachment,
                senderPhoneNumber = senderNumber,
                senderName = senderName,
                senderPhotoUri = senderPhotoUri,
                subscriptionId = row.subscriptionId
            )
        )

        participants.forEach {
            contactsMap[it.rawId] = it
        }
    }

    return messages
}

private fun Context.getMMSSender(msgId: Long): String {
    val uri = "${Mms.CONTENT_URI}/$msgId/addr".toUri()
    val projection = arrayOf(
        Mms.Addr.ADDRESS
    )

    val selection = "${Mms.Addr.TYPE} = ?"
    val selectionArgs = arrayOf(PduHeaders.FROM.toString())

    try {
        val cursor = contentResolver.query(uri, projection, selection, selectionArgs, null)
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getStringValueOrNull(Mms.Addr.ADDRESS).orEmpty()
            }
        }
    } catch (_: Exception) {
    }
    return ""
}

private fun Context.getMmsAttachment(id: Long): MessageAttachment = getMmsAttachments(listOf(id)).getValue(id)

/** The text and media parts of each of MMS [ids], by id; an MMS without parts has an empty one. */
// based on https://stackoverflow.com/a/6446831/1967672
@SuppressLint("NewApi")
private fun Context.getMmsAttachments(ids: List<Long>, showErrors: Boolean = true): Map<Long, MessageAttachment> {
    if (ids.isEmpty()) return emptyMap()
    val uri = if (isQPlus()) {
        Mms.Part.CONTENT_URI
    } else {
        "content://mms/part".toUri()
    }

    val projection = arrayOf(
        Mms._ID,
        Mms.Part.MSG_ID,
        Mms.Part.CONTENT_TYPE,
        Mms.Part.TEXT,
        Mms.Part.FILENAME,
        Mms.Part.NAME,
        Mms.Part.CONTENT_LOCATION,
    )
    val messageAttachments = ids.associateWith { MessageAttachment(it, "", arrayListOf()) }

    val attachmentNames = HashMap<Long, List<String>?>()
    val attachmentCounts = HashMap<Long, Int>()
    ids.distinct().chunked(SQL_IN_CHUNK).forEach { chunk ->
        val selection = "${Mms.Part.MSG_ID} IN (${chunk.joinToString()})"
        queryCursor(uri, projection, selection, showErrors = showErrors) { cursor ->
            val id = cursor.getLongValue(Mms.Part.MSG_ID)
            val messageAttachment = messageAttachments[id] ?: return@queryCursor
            val attachmentCount = attachmentCounts[id] ?: 0
            val partId = cursor.getLongValue(Mms._ID)
            val mimetype = cursor.getStringValueOrNull(Mms.Part.CONTENT_TYPE).orEmpty()
            val filename = cursor.getStringValueOrNull(Mms.Part.FILENAME).orEmpty()
                .ifBlank { cursor.getStringValueOrNull(Mms.Part.NAME).orEmpty() }
                .ifBlank { cursor.getStringValueOrNull(Mms.Part.CONTENT_LOCATION).orEmpty() }
            if (mimetype == "text/plain") {
                messageAttachment.text = cursor
                    .getStringValueOrNull(Mms.Part.TEXT)
                    ?.take(MAX_MESSAGE_LENGTH)
                    .orEmpty()
            } else if (mimetype.startsWith("image/") || mimetype.startsWith("video/")) {
                val fileUri = Uri.withAppendedPath(uri, partId.toString())
                messageAttachment.attachments.add(
                    Attachment(
                        id = partId,
                        messageId = id,
                        uriString = fileUri.toString(),
                        mimetype = mimetype,
                        width = 0,
                        height = 0,
                        filename = filename
                    )
                )
            } else if (mimetype != "application/smil") {
                val attachmentName = filename.ifBlank { attachmentNames[id]?.getOrNull(attachmentCount).orEmpty() }
                val attachment = Attachment(
                    id = partId,
                    messageId = id,
                    uriString = Uri.withAppendedPath(uri, partId.toString()).toString(),
                    mimetype = mimetype,
                    width = 0,
                    height = 0,
                    filename = attachmentName
                )
                messageAttachment.attachments.add(attachment)
                attachmentCounts[id] = attachmentCount + 1
            } else {
                val text = cursor.getStringValueOrNull(Mms.Part.TEXT).orEmpty()
                attachmentNames[id] = try {
                    parseAttachmentNames(text)
                } catch (e: XmlPullParserException) {
                    e.printStackTrace()
                    null
                }
            }
        }
    }

    return messageAttachments
}

private fun Context.getThreadSnippet(threadId: Long): String {
    val sortOrder = "${Mms.DATE} DESC LIMIT 1"
    val latestMms = getMMS(threadId, sortOrder).firstOrNull()
    var snippet = latestMms?.body ?: ""

    val uri = Sms.CONTENT_URI
    val projection = arrayOf(
        Sms.BODY
    )

    // Message.date is in seconds; the SMS table keeps milliseconds.
    val selection = "${Sms.THREAD_ID} = ? AND ${Sms.DATE} > ?"
    val selectionArgs = arrayOf(
        threadId.toString(),
        latestMms?.millis()?.toString() ?: "0"
    )
    try {
        val cursor = contentResolver.query(uri, projection, selection, selectionArgs, "${Sms.DATE} DESC LIMIT 1")
        cursor?.use {
            if (cursor.moveToFirst()) {
                snippet = cursor.getStringValueOrNull(Sms.BODY).orEmpty()
            }
        }
    } catch (_: Exception) {
    }
    return snippet
}
