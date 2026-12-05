package com.afsh.messages.models

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The inbox list redraws a row only when [Conversation.areContentsTheSame] says it changed. */
class ConversationTest {
    private val original = Conversation(
        threadId = 1, snippet = "Preview", date = 1, read = true, title = "Sender", photoUri = "",
        isGroupConversation = false, phoneNumber = "123",
    )

    @Test
    fun `archiving or scheduling a conversation changes its row`() {
        assertTrue(Conversation.areContentsTheSame(original, original.copy()))
        assertFalse(Conversation.areContentsTheSame(original, original.copy(isArchived = true)))
        assertFalse(Conversation.areContentsTheSame(original, original.copy(isScheduled = true)))
    }
}
