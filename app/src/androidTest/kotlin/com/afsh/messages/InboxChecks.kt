package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.InboxFilter
import com.afsh.messages.helpers.category
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.components.ConversationRow
import com.afsh.messages.ui.components.TopDestination
import com.afsh.messages.ui.inbox.InboxAction
import com.afsh.messages.ui.inbox.InboxUiState
import com.afsh.messages.ui.inbox.availableActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** In-memory rows only; the real inbox and settings are never touched. Device-free inbox rules are JVM tests (InboxStateTest, InboxSettingsTest). */
@RunWith(AndroidJUnit4::class)
class InboxChecks {
    // An activity rule so assertions resolve strings in the same locale the screen renders in (the
    // test phone runs Persian, which also localizes digits).
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private fun text(id: Int) = compose.activity.getString(id)

    private fun row(id: Long, title: String, read: Boolean = true, pinned: Boolean = false, muted: Boolean = false, isGroup: Boolean = false, phone: String = "+15551234567") =
        inboxRow(fixtureConversation(id, title, read = read, phone = phone, isGroup = isGroup), pinned = pinned, muted = muted)

    /** Selection swaps the search field for same-height controls; rows must not move under the finger. */
    @Test
    fun selectionKeepsRowsInPlace() {
        var state by mutableStateOf(InboxUiState(rows = listOf(row(1, "Mina"), row(2, "Dad", read = false))))
        compose.setContent {
            AfshTheme(dark = false) {
                TestInbox(state)
            }
        }
        val dadRow = hasContentDescription("Dad", substring = true)
        val before = compose.onNode(dadRow).getUnclippedBoundsInRoot().top
        state = state.copy(selected = setOf(1L))
        compose.onNodeWithText(compose.activity.quantity(R.plurals.inbox_selected, 1)).assertExists()
        check(compose.onNode(dadRow).getUnclippedBoundsInRoot().top == before)
    }

    /** uiautomator clips bounds at the system bar; measure the real Compose touch targets instead. */
    @Test
    fun navigationTargetsAreAtLeast48dp() {
        compose.setContent {
            AfshTheme(dark = false) {
                TestInbox(InboxUiState(rows = listOf(row(1, "Mina"))))
            }
        }
        TopDestination.entries.forEach { compose.onNode(isNavigationItem(text(it.label))).assertHeightIsAtLeast(48.dp) }
        listOf(InboxFilter.ALL.label, InboxFilter.UNREAD.label).forEach {
            compose.onNodeWithText(text(it)).assertHeightIsAtLeast(48.dp)
        }
    }

    /** One-to-one selections; the rest of the selection rules are tested on the JVM (InboxStateTest). Dial needs Android's Patterns. */
    @Test
    fun singleSelectionActions() {
        val single = availableActions(listOf(row(1, "Mina", read = false)), archiveAvailable = true)
        check(InboxAction.DIAL in single && InboxAction.COPY_NUMBER in single && InboxAction.RENAME !in single)
        check(InboxAction.MARK_READ in single && InboxAction.MARK_UNREAD !in single)
        check(InboxAction.DIAL !in availableActions(listOf(row(3, "FILIMO", phone = "FILIMO")), archiveAvailable = true)) {
            "Letter sender ids cannot be dialled"
        }
    }

    private fun conversation(
        title: String,
        phoneNumber: String,
        snippet: String = "hi",
        threadId: Long = 1,
        date: Int = 1,
        isGroup: Boolean = false,
    ) = fixtureConversation(threadId, title, snippet = snippet, date = date, phone = phoneNumber, isGroup = isGroup)

    /** Categories compare numbers with PhoneNumberUtils, so they run on a device. */
    @Test
    fun inboxCategories() {
        check(conversation("Mom", "+15551234567").category() == InboxFilter.PERSONAL)
        check(conversation("Book club", "+1555|+1666", isGroup = true).category() == InboxFilter.PERSONAL)
        check(conversation("+15551234567", "+15551234567").category() == InboxFilter.UNKNOWN)
        check(conversation("FILIMO", "FILIMO").category() == InboxFilter.BUSINESS)
        check(conversation("12345", "12345").category() == InboxFilter.BUSINESS)
        val otp = conversation("+15551234567", "+15551234567", snippet = "Your verification code is 123456")
        check(otp.category() == InboxFilter.BUSINESS)
        check(InboxFilter.UNREAD.matches(otp.copy(read = false)))
        check(!InboxFilter.UNREAD.matches(otp))
        // Unsaved long-number senders still use OTP detection for Business classification.
        val sender = conversation("+15551234567", "+15551234567", snippet = "کد تایید شما ۰۰۷۸۹۰ است")
        check(sender.category() == InboxFilter.BUSINESS)
        check(sender.copy(snippet = "رمز صادر نشد حساب 123456*7890").category() == InboxFilter.UNKNOWN)
    }

    /** At 1.3× text the name wraps, the preview stays one line, and nothing leaves the row (R2-15, D15). */
    @Test
    fun conversationRowLayout() {
        var rtl by mutableStateOf(false)
        val row = row(1, "FILIMO subscription and account notices", read = false, pinned = true, muted = true, phone = "FILIMO")
            .let { it.copy(conversation = it.conversation.copy(snippet = "برای ورود کد تایید را وارد کنید. Your verification code is 123456.", unreadCount = 120)) }
        compose.setContent {
            TestTheme(rtl = rtl, fontScale = 1.3f) {
                Box(Modifier.width(360.dp)) {
                    ConversationRow(row, selected = false, selecting = false, onClick = {}, onLongClick = {})
                }
            }
        }
        for (direction in listOf(false, true)) {
            rtl = direction
            compose.waitForIdle()
            val rowBounds = compose.onNode(hasContentDescription("FILIMO", substring = true)).getUnclippedBoundsInRoot()
            val preview = compose.onNodeWithText("Your verification code", substring = true, useUnmergedTree = true)
            check(preview.textLayout().lineCount == 1) { "Preview wraps (rtl=$direction)" }
            val previewBounds = preview.getUnclippedBoundsInRoot()
            check(previewBounds inside rowBounds) { "Preview leaves the row (rtl=$direction): $previewBounds in $rowBounds" }
            compose.onNodeWithText(compose.activity.localizedNumber(120), useUnmergedTree = true).assertExists()
        }
    }
}
