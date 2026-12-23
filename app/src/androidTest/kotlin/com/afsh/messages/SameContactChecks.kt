package com.afsh.messages

import android.Manifest
import android.content.ContentProviderOperation
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.activities.MainActivity
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.MessagingCache
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * One contact with two numbers, each written with and without its "+" as Android's older threads do: the inbox tells
 * them apart by their last digits, and a search lists each number once. Uses a disposable contact and provider SMS.
 */
@RunWith(AndroidJUnit4::class)
class SameContactChecks {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val messages = mutableListOf<ProviderSms>()
    private var contact: Uri? = null

    @Before
    fun addAContactWithTwoNumbers() {
        withContactsAccess {
            contact = context.contentResolver.applyBatch(
                ContactsContract.AUTHORITY,
                arrayListOf(
                    ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build(),
                    data(StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME, NAME),
                    data(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER, "+98912000$FIRST"),
                    data(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER, "+98912000$SECOND"),
                ),
            ).first().uri
        }
        MessagingCache.contactNumbers = null
        MessagingCache.namePhoto.evictAll()
        val repository = ConversationRepository.from(context)
        listOf("98912000$FIRST", "+98912000$FIRST", "98912000$SECOND", "+98912000$SECOND").forEachIndexed { index, number ->
            messages += ProviderSms(context, number, "Fixture note $index", read = true, date = System.currentTimeMillis() + index)
        }
        messages.map { it.threadId }.distinct().forEach { repository.insertOrUpdate(checkNotNull(repository.conversation(it))) }
    }

    @After
    fun cleanUp() {
        messages.forEach { sms ->
            sms.delete()
            context.messagesDB.deleteThreadMessages(sms.threadId)
            context.conversationsDB.deleteThreadId(sms.threadId)
        }
        withContactsAccess { contact?.let { context.contentResolver.delete(it, null, null) } }
        MessagingCache.contactNumbers = null
        MessagingCache.namePhoto.evictAll()
    }

    private fun data(type: String, column: String, value: String) = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
        .withValue(ContactsContract.Data.MIMETYPE, type).withValue(column, value).build()

    private fun withContactsAccess(block: () -> Unit) {
        val automation = instrumentation.uiAutomation
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CONTACTS)
        try {
            block()
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private fun count(matcher: SemanticsMatcher) = compose.onAllNodes(matcher, useUnmergedTree = true)
        .fetchSemanticsNodes(atLeastOneRootRequired = false).size

    /** Two rows with the name, one for each number. The search field holds the name as well. */
    private fun namesEachNumberOnce() = count(hasText(NAME, substring = true) and !hasSetTextAction()) == 2 &&
        listOf(FIRST, SECOND).all { count(hasText(it, substring = true)) > 0 }

    @Test
    fun aSearchListsEachNumberOnce() = ScreenRecording.of("search-one-row-per-number") {
        val hint = context.getString(R.string.inbox_search_hint)
        // The filter chip has this word too; the results add a heading.
        val heading = context.getString(R.string.search_people)
        val entry = hasText(hint) or hasContentDescription(hint)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(TIMEOUT_MS) { count(entry) > 0 && namesEachNumberOnce() }
            Screenshots.capture("inbox-one-contact-two-numbers")
            compose.onAllNodes(entry, useUnmergedTree = true).onFirst().performClick()
            compose.waitUntil(TIMEOUT_MS) { count(hasSetTextAction()) > 0 }
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput(NAME)
            compose.waitUntil(TIMEOUT_MS) { count(hasText(heading, ignoreCase = true)) > 1 && namesEachNumberOnce() }
            Screenshots.capture("search-one-contact-two-numbers")
        }
    }

    private companion object {
        const val NAME = "پدر"
        const val FIRST = "0317"
        const val SECOND = "0328"
        const val TIMEOUT_MS = 15_000L
    }
}
