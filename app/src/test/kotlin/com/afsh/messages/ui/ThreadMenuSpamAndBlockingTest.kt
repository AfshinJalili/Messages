package com.afsh.messages.ui

import com.afsh.messages.ui.thread.ThreadMenuAction
import com.afsh.messages.ui.thread.ThreadFacts
import com.afsh.messages.ui.thread.threadMenuActions
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Spam and blocking entry in the conversation menu does not depend on the sender. */
class ThreadMenuSpamAndBlockingTest {
    @Test
    fun `spam and blocking is offered on one-to-one and group threads alike`() {
        val single = threadMenuActions(ThreadFacts(participantCount = 1, hasConversation = true, hasItems = true, firstNumber = "0912"))
        val group = threadMenuActions(ThreadFacts(participantCount = 3, hasConversation = true, hasItems = true))
        assertTrue(ThreadMenuAction.SPAM_AND_BLOCKING in single)
        assertTrue(ThreadMenuAction.SPAM_AND_BLOCKING in group)
    }

    @Test
    fun `the sender's current rule does not change the menu`() {
        val facts = ThreadFacts(participantCount = 1, hasConversation = true, hasItems = true)
        val plain = threadMenuActions(facts)
        assertTrue(plain == threadMenuActions(facts.copy(alwaysSpam = true)))
        assertTrue(plain == threadMenuActions(facts.copy(blockedOnPhone = true)))
    }
}
