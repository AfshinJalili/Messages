package com.afsh.messages.receivers

import com.afsh.messages.models.Message
import com.afsh.messages.receivers.DirectReplyReceiver.Companion.replyRecipients
import com.afsh.messages.receivers.DirectReplyReceiver.Companion.sentReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val INBOX = 1
private const val SENT = 2
private const val OUTBOX = 4

private fun row(id: Long, type: Int, body: String, isMms: Boolean = false) = Message(
    id = id, body = body, type = type, status = -1, participants = ArrayList(), date = id.toInt(), read = true,
    threadId = 9, isMMS = isMms, attachment = null, senderPhoneNumber = "", senderName = "", senderPhotoUri = "",
    subscriptionId = 1,
)

class DirectReplyReceiverTest {

    @Test
    fun `a group reply goes to everyone in the thread, not only the sender`() {
        assertEquals(listOf("111", "222", "333"), replyRecipients(listOf("111", "222", "333"), notificationSender = "222"))
    }

    @Test
    fun `a thread whose people can't be read replies to the notification's sender`() {
        assertEquals(listOf("222"), replyRecipients(emptyList(), notificationSender = "222"))
        assertEquals(emptyList<String>(), replyRecipients(emptyList(), notificationSender = null))
    }

    @Test
    fun `the reply is the newest outgoing message with its text`() {
        val newest = listOf(row(1, SENT, "ok"), row(2, INBOX, "see you"), row(3, OUTBOX, "ok"))
        assertEquals(3L, sentReply(newest, "ok")?.id)
    }

    @Test
    fun `an incoming message with the same text, arriving while the reply sends, is not the reply`() {
        val newest = listOf(row(1, OUTBOX, "ok", isMms = true), row(2, INBOX, "ok"))
        val reply = sentReply(newest, "ok")
        assertEquals(1L to true, reply?.let { it.id to it.isMMS })
    }

    @Test
    fun `a reply that was not stored is not found`() {
        assertNull(sentReply(listOf(row(1, INBOX, "ok"), row(2, SENT, "earlier")), "ok"))
    }
}
