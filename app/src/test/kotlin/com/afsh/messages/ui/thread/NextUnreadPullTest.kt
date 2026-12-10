package com.afsh.messages.ui.thread

import com.afsh.messages.helpers.nextUnreadConversation
import com.afsh.messages.models.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextUnreadPullTest {
    private fun conversation(
        id: Long,
        date: Int,
        read: Boolean = false,
        unreadCount: Int = if (read) 0 else 1,
        archived: Boolean = false,
        allSpam: Boolean = false,
    ) = Conversation(
        threadId = id,
        snippet = "s$id",
        date = date,
        read = read,
        title = "Chat $id",
        photoUri = "",
        isGroupConversation = false,
        phoneNumber = "+1555000$id",
        isArchived = archived,
        unreadCount = unreadCount,
        allSpam = allSpam,
    )

    @Test
    fun `next unread picks the top unread inbox conversation excluding current, archived, and spam`() {
        val list = listOf(
            conversation(1, date = 500, read = false),
            conversation(2, date = 400, read = false, archived = true),
            conversation(3, date = 450, read = false, allSpam = true),
            conversation(4, date = 300, read = true),
            conversation(5, date = 200, read = false),
            conversation(6, date = 100, read = false),
        )
        assertEquals(5L, list.nextUnreadConversation(currentThreadId = 1L, pinned = emptySet())?.threadId)
        assertEquals(6L, list.nextUnreadConversation(currentThreadId = 1L, pinned = setOf("6"))?.threadId)
    }

    @Test
    fun `next unread returns null when no other unread conversations exist`() {
        val list = listOf(
            conversation(1, date = 500, read = false),
            conversation(2, date = 400, read = true),
            conversation(3, date = 300, read = false, archived = true),
        )
        assertNull(list.nextUnreadConversation(currentThreadId = 1L, pinned = emptySet()))
    }

    @Test
    fun `damped pull grows monotonically and stays below max pull`() {
        assertEquals(0f, dampedPullPx(0f, 140f))
        assertEquals(0f, dampedPullPx(-20f, 140f))
        val mid = dampedPullPx(90f, 140f)
        val high = dampedPullPx(200f, 140f)
        assertTrue(mid > 0f && high > mid && high < 140f)
    }

    @Test
    fun `pull progress clamps cleanly between 0 and 1`() {
        assertEquals(0f, pullProgress(0f, 68f))
        assertEquals(0.5f, pullProgress(34f, 68f), 0.001f)
        assertEquals(1f, pullProgress(68f, 68f), 0.001f)
        assertEquals(1f, pullProgress(120f, 68f), 0.001f)
        assertEquals(0f, pullProgress(50f, 0f))
    }
}
