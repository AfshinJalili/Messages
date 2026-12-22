package com.afsh.messages.helpers

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.afsh.commons.extensions.getStringValue
import com.afsh.commons.extensions.hasPermission
import com.afsh.commons.extensions.isSameNumber
import com.afsh.commons.extensions.normalizePhoneNumber
import com.afsh.commons.extensions.queryCursor
import com.afsh.commons.extensions.trimToComparableNumber
import com.afsh.commons.helpers.MyContactsContentProvider
import com.afsh.commons.helpers.PERMISSION_READ_CONTACTS

/** One number of someone in the address book. */
data class ContactNumber(val name: String, val number: String, val photoUri: String)

/**
 * The [contacts] that [query] finds and that no conversation in [shown] (their numbers) already stands for, one
 * row per number, by name.
 */
fun contactsWithoutConversation(
    contacts: List<ContactNumber>,
    shown: Collection<String>,
    query: SearchQuery,
): List<ContactNumber> {
    // The short key narrows the pairs down; isSameNumber decides.
    val shownByKey = shown.groupBy { it.trimToComparableNumber() }
    return contacts
        .filter { query.matches(it.name) || query.matchesNumber(it.number) }
        .filterNot { contact ->
            shownByKey[contact.number.trimToComparableNumber()].orEmpty().any { it.isSameNumber(contact.number) }
        }
        .distinctBy { it.name to it.number.trimToComparableNumber() }
        .sortedBy { it.name.lowercase() }
}

/** Every number in the phone's contacts and in the private contacts app; none without the contacts permission. */
fun Context.readContactNumbers(): List<ContactNumber> {
    val numbers = ArrayList<ContactNumber>()
    if (hasPermission(PERMISSION_READ_CONTACTS)) {
        val projection = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER, Phone.PHOTO_THUMBNAIL_URI)
        queryCursor(Phone.CONTENT_URI, projection) { cursor ->
            val name = cursor.getStringValue(Phone.DISPLAY_NAME) ?: return@queryCursor
            val photoUri = cursor.getStringValue(Phone.PHOTO_THUMBNAIL_URI).orEmpty()
            val number = cursor.getStringValue(Phone.NORMALIZED_NUMBER)
                ?: cursor.getStringValue(Phone.NUMBER)?.normalizePhoneNumber()
            if (!number.isNullOrEmpty()) numbers += ContactNumber(name, number, photoUri)
        }
    }
    val withNumbersOnly = arrayOf("0", "1")
    val privateContacts = runCatching {
        contentResolver.query(MyContactsContentProvider.CONTACTS_CONTENT_URI, null, null, withNumbersOnly, null)
    }.getOrNull()
    MyContactsContentProvider.getSimpleContacts(this, privateContacts).forEach { contact ->
        contact.phoneNumbers.forEach {
            numbers += ContactNumber(contact.name, it.normalizedNumber.ifEmpty { it.value }, contact.photoUri)
        }
    }
    return numbers
}
