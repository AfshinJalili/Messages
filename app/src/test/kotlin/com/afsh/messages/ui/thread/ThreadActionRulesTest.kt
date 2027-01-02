package com.afsh.messages.ui.thread

import com.afsh.messages.models.Attachment
import com.afsh.messages.models.MessageAttachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which actions the selection bar offers, moved from MessageActionChecks: plain rules need no device. The tap
 * sheet's rules, including a scheduled message's, are in ThreadStateHolderTest.
 */
class ThreadActionRulesTest {
    private val one = message(1, body = "First")
    private val two = message(2, body = "Second")
    private val selectedOne = ThreadUiState(items = listOf(one, two), selected = setOf(one.getStableId()))
    private val both = selectedOne.copy(selected = setOf(one.getStableId(), two.getStableId()))

    @Test
    fun `one plain message puts copy, forward, star and delete on the bar and the rest under more`() {
        val (bar, overflow) = selectionActions(selectedOne).splitForBar()
        assertEquals(listOf(MessageAction.COPY, MessageAction.FORWARD, MessageAction.STAR, MessageAction.DELETE), bar)
        assertTrue(overflow.containsAll(listOf(MessageAction.SHARE, MessageAction.SELECT_TEXT, MessageAction.DETAILS, MessageAction.SELECT_ALL)))
        assertFalse("Plain messages have nothing to save", MessageAction.SAVE_AS in overflow)
    }

    @Test
    fun `several messages can be forwarded together, but not shared or detailed`() {
        val many = selectionActions(both)
        assertTrue(MessageAction.FORWARD in many)
        assertFalse(MessageAction.SHARE in many || MessageAction.DETAILS in many)
    }

    @Test
    fun `sending to another number is offered on my own message to someone with more than one`() {
        val sent = one.copy(type = 2)
        fun state(vararg numbers: String) = ThreadUiState(
            header = ThreadHeaderState(
                numbers = numbers.map { NumberOption(it, it, lastMessage = null, current = false) },
            ),
            items = listOf(sent),
        )
        assertTrue(MessageAction.OTHER_NUMBER in tapActions(sent, state("1", "2")))
        assertFalse(MessageAction.OTHER_NUMBER in tapActions(sent, state()))
        assertFalse(MessageAction.OTHER_NUMBER in tapActions(one.copy(type = 1), state("1", "2")))
    }

    @Test
    fun `starred messages offer unstar, and the recycle bin offers restore instead of star`() {
        val starred = selectionActions(both.copy(starred = setOf(one.starKey(), two.starKey())))
        assertTrue(MessageAction.UNSTAR in starred && MessageAction.STAR !in starred)
        val recycled = selectionActions(both.copy(isRecycleBin = true))
        assertTrue(MessageAction.RESTORE in recycled && MessageAction.STAR !in recycled)
    }

    @Test
    fun `a scheduled message is never sent or detailed from the bar`() {
        assertFalse(MessageAction.SEND_NOW in selectionActions(selectedOne))
        val later = message(3, body = "Later").copy(isScheduled = true)
        val scheduled = ThreadUiState(items = listOf(later), selected = setOf(later.getStableId()))
        assertFalse("13 is for messages that exist", MessageAction.DETAILS in selectionActions(scheduled))
        assertFalse(MessageAction.SEND_NOW in selectionActions(scheduled) || MessageAction.EDIT_SCHEDULED in selectionActions(scheduled))
    }

    @Test
    fun `an SMS and an MMS with the same id select separately`() {
        val mms = one.copy(isMMS = true)
        val collided = ThreadUiState(items = listOf(one, mms), selected = setOf(one.getStableId()))
        assertEquals(listOf(one), collided.selectedMessages)
    }

    @Test
    fun `save as appears when any selected message has an attachment`() {
        val photo = Attachment(null, 4, "content://fixture/photo", "image/jpeg", 0, 0, "photo.jpg")
        val withPhoto = message(4).copy(attachment = MessageAttachment(4, "", arrayListOf(photo)))
        val mixed = ThreadUiState(items = listOf(withPhoto, two), selected = setOf(withPhoto.getStableId(), two.getStableId()))
        assertTrue(MessageAction.SAVE_AS in selectionActions(mixed))
    }

    @Test
    fun `failed messages hide star, unstar and share in selection mode`() {
        val failed = message(5, body = "Oops").copy(type = 5) // Telephony.Sms.MESSAGE_TYPE_FAILED
        val state = ThreadUiState(items = listOf(failed), selected = setOf(failed.getStableId()))
        val actions = selectionActions(state)
        assertFalse(MessageAction.STAR in actions)
        assertFalse(MessageAction.UNSTAR in actions)
        assertFalse(MessageAction.SHARE in actions)
        assertTrue(MessageAction.COPY in actions)
        assertTrue(MessageAction.DELETE in actions)
    }
}
