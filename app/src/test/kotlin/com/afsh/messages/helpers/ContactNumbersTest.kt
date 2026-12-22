package com.afsh.messages.helpers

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
            mapOf(10L to "موبایل", 11L to "کار"),
            contacts.labelsToTellApart(
                mapOf(10L to "09121111111", 11L to "+982122222222", 12L to "+989124444444", 13L to "Snapp"),
            ),
        )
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
