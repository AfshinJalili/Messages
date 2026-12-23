package com.afsh.messages.helpers

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.afsh.commons.extensions.getIntValue
import com.afsh.commons.extensions.getLongValue
import com.afsh.commons.extensions.getStringValue
import com.afsh.commons.extensions.hasPermission
import com.afsh.commons.extensions.isSameNumber
import com.afsh.commons.extensions.normalizePhoneNumber
import com.afsh.commons.extensions.queryCursor
import com.afsh.commons.extensions.trimToComparableNumber
import com.afsh.commons.helpers.MyContactsContentProvider
import com.afsh.commons.helpers.PERMISSION_READ_CONTACTS
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.models.Conversation

/** One number of someone in the address book. */
data class ContactNumber(
    val name: String,
    val number: String,
    val photoUri: String,
    /** Which contact the number belongs to; numbers of one contact share it. */
    val contactId: Long = 0,
    /** The number's kind in the app's language: "Mobile", "Work", or the person's own label. */
    val label: String = "",
)

/**
 * Tells the numbers of one contact apart. A contact with one number needs no label; for the rest a number reads as
 * its kind, with its last digits when two numbers are of the same kind.
 */
class ContactNumbers(numbers: List<ContactNumber>) {
    private val byKey = numbers.groupBy { it.number.trimToComparableNumber() }
    private val byContact = numbers.groupBy { it.contactId }
        .mapValues { (_, own) -> own.distinctBy { it.number.trimToComparableNumber() } }

    private fun find(number: String): ContactNumber? =
        byKey[number.trimToComparableNumber()]?.firstOrNull { it.number.isSameNumber(number) }

    /** Every number of the contact [number] belongs to, itself included; empty when that is the only one. */
    fun ofSameContact(number: String): List<ContactNumber> =
        find(number)?.let { byContact[it.contactId] }?.takeIf { it.size > 1 }.orEmpty()

    /** [number]'s label among its contact's numbers, or null when the contact has no other. */
    fun label(number: String): String? {
        val siblings = ofSameContact(number)
        val own = siblings.firstOrNull { it.number.isSameNumber(number) } ?: return null
        val sameKind = siblings.count { it.label == own.label } > 1
        val tail = "…" + own.number.takeLast(TAIL_DIGITS)
        return when {
            own.label.isEmpty() -> tail
            sameKind -> "${own.label} $tail"
            else -> own.label
        }
    }

    /** The last digits of [number], enough of them to tell it from its contact's others; null when it has none. */
    private fun ending(number: String): String? {
        val siblings = ofSameContact(number).map { it.number }
        val own = siblings.firstOrNull { it.isSameNumber(number) } ?: return null
        val digits = (TAIL_DIGITS..own.length).firstOrNull { count ->
            siblings.count { it.takeLast(count) == own.takeLast(count) } == 1
        }
        return own.takeLast(digits ?: own.length)
    }

    /**
     * The last digits of each number in [numbers] (by thread) whose contact has a conversation on another number
     * there too: short in every language, unlike the number's kind. A contact with one reads as it always did.
     */
    fun <K> labelsToTellApart(numbers: Map<K, String>): Map<K, String> = numbers.entries
        .groupBy { find(it.value)?.contactId }
        .filter { (contact, threads) ->
            contact != null && threads.distinctBy { it.value.trimToComparableNumber() }.size > 1
        }
        .values.flatten()
        .mapNotNull { (thread, number) -> ending(number)?.let { thread to it } }
        .toMap()

    companion object {
        private const val TAIL_DIGITS = 4

        /** Blocking. The address book, cached until it changes (see [MessagingCache]). */
        fun of(context: Context): ContactNumbers = MessagingCache.contactNumbers
            ?: ContactNumbers(context.applicationContext.readContactNumbers())
                .also { MessagingCache.contactNumbers = it }
    }
}

/**
 * One conversation per number, the newest. Android can keep several threads for one number, written "98912…" in an
 * old one and "+98912…" in a new one, and in a list of people those read as the same person again and again.
 */
fun List<Conversation>.newestPerNumber(): List<Conversation> {
    val kept = HashMap<String, MutableList<Conversation>>()
    val newest = sortedByDescending { it.date }.filter { conversation ->
        // Without a number there is nothing to be the same.
        if (conversation.isGroupConversation || conversation.phoneNumber.isBlank()) return@filter true
        val sameKey = kept.getOrPut(conversation.phoneNumber.trimToComparableNumber()) { ArrayList() }
        sameKey.none { it.phoneNumber.isSameNumber(conversation.phoneNumber) }.also { if (it) sameKey += conversation }
    }.mapTo(HashSet()) { it.threadId }
    return filter { it.threadId in newest }
}

/** Blocking. [threadId] and every other thread Android keeps for the same number (see [newestPerNumber]). */
fun Context.threadsOfSameNumber(threadId: Long): Set<Long> = conversationsDB.getAll().threadsOfSameNumber(threadId)

internal fun List<Conversation>.threadsOfSameNumber(threadId: Long): Set<Long> {
    val people = filterNot { it.isGroupConversation || it.phoneNumber.isBlank() }
    val own = people.firstOrNull { it.threadId == threadId } ?: return setOf(threadId)
    return people.filter { it.phoneNumber.isSameNumber(own.phoneNumber) }.mapTo(hashSetOf(threadId)) { it.threadId }
}

/** Blocking. The label that tells thread [threadId] with [number] from another chat with the same contact, or null. */
fun Context.numberLabel(threadId: Long, number: String): String? {
    val contacts = ContactNumbers.of(this)
    if (contacts.ofSameContact(number).isEmpty()) return null
    val threads = conversationsDB
        .getAll()
        .filterNot { it.isGroupConversation }
        .associate { it.threadId to it.phoneNumber }
    return contacts.labelsToTellApart(threads + (threadId to number))[threadId]
}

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
        val projection = arrayOf(
            Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER, Phone.PHOTO_THUMBNAIL_URI,
            Phone.CONTACT_ID, Phone.TYPE, Phone.LABEL,
        )
        queryCursor(Phone.CONTENT_URI, projection) { cursor ->
            val name = cursor.getStringValue(Phone.DISPLAY_NAME) ?: return@queryCursor
            val photoUri = cursor.getStringValue(Phone.PHOTO_THUMBNAIL_URI).orEmpty()
            val number = cursor.getStringValue(Phone.NORMALIZED_NUMBER)
                ?: cursor.getStringValue(Phone.NUMBER)?.normalizePhoneNumber()
            if (!number.isNullOrEmpty()) {
                val label = Phone.getTypeLabel(
                    resources,
                    cursor.getIntValue(Phone.TYPE),
                    cursor.getStringValue(Phone.LABEL),
                )
                numbers += ContactNumber(
                    name,
                    number,
                    photoUri,
                    cursor.getLongValue(Phone.CONTACT_ID),
                    label.toString(),
                )
            }
        }
    }
    val withNumbersOnly = arrayOf("0", "1")
    val privateContacts = runCatching {
        contentResolver.query(MyContactsContentProvider.CONTACTS_CONTENT_URI, null, null, withNumbersOnly, null)
    }.getOrNull()
    MyContactsContentProvider.getSimpleContacts(this, privateContacts).forEach { contact ->
        contact.phoneNumbers.forEach {
            val label = Phone.getTypeLabel(resources, it.type, it.label).toString()
            // Negative, so a private contact never shares an id with one of the phone's.
            numbers += ContactNumber(
                contact.name,
                it.normalizedNumber.ifEmpty { it.value },
                contact.photoUri,
                -contact.rawId.toLong(),
                label,
            )
        }
    }
    return numbers
}
