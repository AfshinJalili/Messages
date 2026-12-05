package com.afsh.messages.receivers

import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.models.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Telephony, Room and the app's events in memory; each step the store takes is recorded in order. */
private class FakeIncomingPlatform : IncomingSmsStore.Platform {
    val steps = ArrayList<String>()
    var telephonyId = 41L
    var spam: Int? = null
    val cached = ArrayList<Message>()
    val published = ArrayList<MessagingEvent.IncomingMessage>()

    override fun insertInTelephony(sms: IncomingSms, threadId: Long, date: Long, subscriptionId: Int): Long {
        steps += "telephony ${sms.address}: ${sms.body}"
        return telephonyId
    }
    override fun refused() {
        steps += "refused"
    }
    override fun spamReason(address: String, body: String): Int? {
        steps += "classify"
        return spam
    }
    override fun markSpam(messageId: Long, threadId: Long, reason: Int) {
        steps += "spam $messageId in $threadId"
    }
    override fun photoUri(address: String): String {
        steps += "photo"
        return "photo:$address"
    }
    override fun writeConversation(threadId: Long) {
        steps += "conversation $threadId"
    }
    override fun senderName(address: String): String {
        steps += "name"
        return "Mina"
    }
    override fun cacheMessage(message: Message) {
        cached += message
        steps += "room ${message.id}"
    }
    override fun unarchiveIfAllowed(threadId: Long) {
        steps += "unarchive $threadId"
    }
    override fun publish(event: MessagingEvent.IncomingMessage) {
        published += event
        steps += "alert ${event.messageId}"
    }
}

private fun part(body: String?, address: String? = "+98912", subject: String? = null, status: Int = -1) =
    SmsPart(address, body, subject, status)

class SmsReceiverTest {
    private val platform = FakeIncomingPlatform()
    private val store = IncomingSmsStore(platform)
    private val sms = IncomingSms(address = "+98912", subject = "", body = "hello", status = -1)

    @Test
    fun `a long SMS is its parts' text in order, with the last part's sender, subject and status`() {
        val parts = listOf(part("Hel", address = "+1"), part("lo, ", status = 3), part("world", subject = "s", status = 0))
        assertEquals(IncomingSms(address = "+98912", subject = "s", body = "Hello, world", status = 0), assembleIncomingSms(parts, "Unknown"))
    }

    @Test
    fun `a part that could not be read is left out and the rest is kept`() {
        val parts = listOf(part("one "), null, part("three"))
        assertEquals("one three", assembleIncomingSms(parts, "Unknown")?.body)
    }

    @Test
    fun `an SMS with no readable part is not stored`() {
        assertNull(assembleIncomingSms(listOf(null, null), "Unknown"))
        assertNull(assembleIncomingSms(emptyList(), "Unknown"))
    }

    @Test
    fun `a part without a body adds no text`() {
        assertEquals("ab", assembleIncomingSms(listOf(part("a"), part(null), part("b")), "Unknown")?.body)
    }

    @Test
    fun `a blank or missing sender is stored as unknown`() {
        assertEquals("Unknown", assembleIncomingSms(listOf(part("x", address = null)), "Unknown")?.address)
        assertEquals("Unknown", assembleIncomingSms(listOf(part("x", address = " ")), "Unknown")?.address)
    }

    @Test
    fun `an SMS is stored in Telephony first, then Room, then alerts`() {
        store.store(sms, threadId = 7, date = 120_000, subscriptionId = 2)

        assertEquals(
            listOf("telephony +98912: hello", "classify", "photo", "conversation 7", "name", "room 41", "unarchive 7", "alert 41"),
            platform.steps,
        )
        val message = platform.cached.single()
        assertEquals(listOf(41L, 7L, 120, 2, false), listOf(message.id, message.threadId, message.date, message.subscriptionId, message.isMMS))
        assertEquals("Mina" to "photo:+98912", message.senderName to message.senderPhotoUri)
        assertEquals(false, platform.published.single().isSpam)
    }

    @Test
    fun `an SMS Telephony refused writes nothing to Room and does not alert`() {
        platform.telephonyId = 0

        store.store(sms, threadId = 7, date = 120_000, subscriptionId = 2)

        assertEquals(listOf("telephony +98912: hello", "refused"), platform.steps)
    }

    @Test
    fun `spam is marked before the conversation row is written, and its alert says spam`() {
        platform.spam = 4

        store.store(sms, threadId = 7, date = 120_000, subscriptionId = 2)

        val marked = platform.steps.indexOf("spam 41 in 7")
        assertTrue(marked >= 0 && marked < platform.steps.indexOf("conversation 7"))
        assertTrue(platform.published.single().isSpam)
    }
}
