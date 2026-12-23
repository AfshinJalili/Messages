package com.afsh.messages.helpers

import com.afsh.messages.extensions.withMissingPlus
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.thread.isPhoneNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactNumbersTest {
    private val contacts = ContactNumbers(
        listOf(
            ContactNumber("علی", "+989121111111", "", contactId = 1, label = "موبایل"),
            ContactNumber("علی", "+982122222222", "", contactId = 1, label = "کار"),
            ContactNumber("مینا", "+989123333333", "", contactId = 2, label = "موبایل"),
            ContactNumber("رضا", "+989124444444", "", contactId = 3, label = "موبایل"),
            ContactNumber("رضا", "+989125555555", "", contactId = 3, label = "موبایل"),
            // The same number saved twice, as two accounts do.
            ContactNumber("رضا", "09125555555", "", contactId = 3, label = "موبایل"),
        ),
    )

    @Test
    fun `a number is labelled only when its contact has another`() {
        assertEquals("موبایل", contacts.label("09121111111"))
        assertEquals("کار", contacts.label("+982122222222"))
        assertNull(contacts.label("+989123333333"))
        assertNull(contacts.label("+989120000000"))
        assertNull(contacts.label("Snapp"))
    }

    @Test
    fun `two numbers of one kind show their last digits`() {
        assertEquals("موبایل …4444", contacts.label("+989124444444"))
        assertEquals(2, contacts.ofSameContact("+989125555555").size)
    }

    @Test
    fun `chats are told apart only when the contact has more than one`() {
        assertEquals(
            mapOf(10L to "1111", 11L to "2222"),
            contacts.labelsToTellApart(
                mapOf(10L to "09121111111", 11L to "+982122222222", 12L to "+989124444444", 13L to "Snapp"),
            ),
        )
    }

    @Test
    fun `two threads of one number are not two numbers`() {
        assertEquals(
            emptyMap<Long, String>(),
            contacts.labelsToTellApart(mapOf(10L to "989121111111", 11L to "+989121111111")),
        )
    }

    @Test
    fun `numbers with the same ending show one digit more`() {
        val twins = ContactNumbers(
            listOf(
                ContactNumber("سارا", "+989121114444", "", contactId = 1),
                ContactNumber("سارا", "+989122224444", "", contactId = 1),
            ),
        )
        assertEquals(
            mapOf(1L to "14444", 2L to "24444"),
            twins.labelsToTellApart(mapOf(1L to "+989121114444", 2L to "+989122224444")),
        )
    }

    @Test
    fun `a number shows once in a list of people, with its newest thread`() {
        fun chat(id: Long, number: String, date: Int, group: Boolean = false) = Conversation(
            threadId = id, snippet = "", date = date, read = true, title = "پدر", photoUri = "",
            isGroupConversation = group, phoneNumber = number,
        )
        val chats = listOf(
            chat(1, "989121111111", date = 10),
            chat(2, "+989121111111", date = 30),
            chat(3, "+989122222222", date = 20),
            chat(4, "+989121111111", date = 5, group = true),
            chat(5, "Snapp", date = 4),
        )
        assertEquals(listOf(2L, 3L, 4L, 5L), chats.newestPerNumber().map { it.threadId })
        assertEquals(setOf(1L, 2L), chats.threadsOfSameNumber(1))
    }

    @Test
    fun `chats without a number are not one another's`() {
        val chats = listOf(chat(1, "", date = 10), chat(2, "", date = 30))
        assertEquals(listOf(1L, 2L), chats.newestPerNumber().map { it.threadId })
        assertEquals(setOf(1L), chats.threadsOfSameNumber(1))
    }

    @Test
    fun `a full number without its plus is looked up with it`() {
        assertEquals("+989121111111", "989121111111".withMissingPlus())
        listOf("+989121111111", "09121111111", "50004175", "Snapp", "").forEach { assertNull(it, it.withMissingPlus()) }
    }

    @Test
    fun `only real phone numbers offer to call`() {
        listOf(
            "0912 345 6789",
            "+98 21 2222 2222",
            "۰۹۱۲۳۴۵۶۷۸۹",
            "021-22222222",
        ).forEach { assertTrue(it, isPhoneNumber(it)) }
        listOf(
            "123456",
            "2,500,000",
            "6037-9911-2233-4455",
            "1405/09/30",
            "10:30",
        ).forEach { assertFalse(it, isPhoneNumber(it)) }
    }
}
