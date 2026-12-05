package com.afsh.messages

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.Message
import com.afsh.messages.models.MessageAttachment
import com.afsh.messages.ui.inbox.InboxRow
import java.util.Calendar
import java.util.Locale

/**
 * A message for in-memory screens and disposable Room rows. By default a read, received SMS on
 * thread 1; name only what the check is about.
 */
fun fixtureMessage(
    id: Long,
    body: String = "m$id",
    threadId: Long = 1L,
    date: Int = 1_750_000_000,
    read: Boolean = true,
    type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX,
    status: Int = -1,
    isMms: Boolean = false,
    attachment: MessageAttachment? = null,
    address: String = "5550100777",
    senderName: String = "",
    subscriptionId: Int = -1,
    scheduled: Boolean = false,
) = Message(
    id = id, body = body, type = type, status = status, participants = ArrayList(), date = date, read = read,
    threadId = threadId, isMMS = isMms, attachment = attachment, senderPhoneNumber = address, senderName = senderName,
    senderPhotoUri = "", subscriptionId = subscriptionId, isScheduled = scheduled,
)

/** A conversation for in-memory screens and disposable Room rows; by default a read one-to-one thread. */
fun fixtureConversation(
    threadId: Long,
    title: String,
    snippet: String = "hi",
    date: Int = 1,
    read: Boolean = true,
    phone: String = "5550100",
    isGroup: Boolean = false,
    scheduled: Boolean = false,
    archived: Boolean = false,
    unreadCount: Int = 0,
    messageCount: Int = 0,
) = Conversation(
    threadId = threadId, snippet = snippet, date = date, read = read, title = title, photoUri = "",
    isGroupConversation = isGroup, phoneNumber = phone, isScheduled = scheduled, isArchived = archived,
    unreadCount = unreadCount, messageCount = messageCount,
)

/** An inbox row around [conversation]. */
fun inboxRow(conversation: Conversation, draft: String? = null, pinned: Boolean = false, muted: Boolean = false) =
    InboxRow(conversation, draft = draft, pinned = pinned, muted = muted)

/** The two rows the inbox notices and list-pane checks are shown and captured with. */
val sampleInboxRows = listOf(
    inboxRow(fixtureConversation(1, "Mina Farahani", snippet = "The train leaves at six.", phone = "5550142")),
    inboxRow(fixtureConversation(2, "Dad", snippet = "Photo • That’s the one!", phone = "5550176")),
)

/** [count] written the way the screen writes numbers: in the app locale's digits. */
fun Context.localizedNumber(count: Int): String = String.format(resources.configuration.locales.get(0) ?: Locale.getDefault(), "%d", count)

/** The plural [id] for [count], with the count filled in. */
fun Context.quantity(id: Int, count: Int): String = resources.getQuantityString(id, count, count)

/**
 * [hour]:[minute] today, or [daysAgo] calendar days back, in milliseconds. Screens label days by the calendar, so a
 * fixture that must land on "yesterday" steps back a calendar day: now minus 24 hours is two days back, or still
 * today, next to a daylight-saving change.
 */
fun localTime(hour: Int, minute: Int = 0, daysAgo: Int = 0): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, -daysAgo)
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** A number no real thread uses, different on every call, for checks that write Telephony rows. */
fun uniqueTestNumber(): String = "555" + (System.nanoTime() % 10_000_000).toString().padStart(7, '0')

/**
 * An SMS stored in the device's Telephony provider, in the thread of [address]: a received one unless [box] says
 * otherwise. Only the default SMS app may write it; [delete] it in a finally block. Nothing is sent.
 */
class ProviderSms(
    private val context: Context,
    val address: String,
    val body: String,
    read: Boolean = false,
    val date: Long = System.currentTimeMillis(),
    box: Uri = Telephony.Sms.Inbox.CONTENT_URI,
) {
    val threadId: Long = context.getThreadId(address).also { check(it != 0L) { "No Telephony thread for $address" } }
    private val uri: Uri = checkNotNull(
        context.contentResolver.insert(box, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.READ, if (read) 1 else 0)
            put(Telephony.Sms.SEEN, if (read) 1 else 0)
            put(Telephony.Sms.THREAD_ID, threadId)
        }),
    ) { "Telephony refused the SMS; is this the default SMS app?" }
    val id: Long = ContentUris.parseId(uri)

    fun delete() {
        context.contentResolver.delete(uri, null, null)
    }
}
