package com.afsh.messages

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.afsh.messages.activities.LockedChatsActivity
import com.afsh.messages.activities.MainActivity
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.extensions.shortcutHelper
import com.afsh.messages.helpers.AttentionDecision
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.ui.thread.THREAD_LIST_TAG
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A locked chat shows nothing of itself until its code is given, whichever way it is reached. Inserts one disposable
 * provider SMS; never sends any. Requires the default SMS role.
 */
@RunWith(AndroidJUnit4::class)
class LockedChatChecks {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val tasks get() = context.getSystemService(ActivityManager::class.java).appTasks
    private val lock = ChatLock.from(context)
    private lateinit var sms: ProviderSms
    private lateinit var savedCode: String

    @Before
    fun lockAChat() {
        savedCode = context.config.chatLockHash
        sms = ProviderSms(context, uniqueTestNumber(), SECRET, read = true)
        val repository = ConversationRepository.from(context)
        repository.insertOrUpdate(checkNotNull(repository.conversation(sms.threadId)))
        lock.setCode(CODE)
        lock.lock(setOf(sms.threadId))
        ChatLock.open = false
    }

    @After
    fun forgetIt() {
        tasks.forEach { it.finishAndRemoveTask() }
        lock.unlock(setOf(sms.threadId))
        context.config.chatLockHash = savedCode
        ChatLock.open = false
        sms.delete()
        context.messagesDB.deleteThreadMessages(sms.threadId)
        context.conversationsDB.deleteThreadId(sms.threadId)
    }

    private fun text(id: Int) = context.getString(id)
    private val secret = hasText(SECRET, substring = true) or hasContentDescription(SECRET, substring = true)
    private val codePage = hasText(text(R.string.chat_code_enter))

    private fun shows(matcher: SemanticsMatcher) = compose.onAllNodes(matcher, useUnmergedTree = true)
        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private fun awaitShown(matcher: SemanticsMatcher) = compose.waitUntil(TIMEOUT_MS) { shows(matcher) }

    private fun enter(code: String) {
        compose.onNode(hasContentDescription(text(R.string.chat_code))).performTextInput(code)
        compose.onNode(hasText(text(R.string.chat_code_open)) and hasClickAction()).performClick()
    }

    private fun opensAfterItsCode() {
        awaitShown(codePage)
        assertFalse("Nothing of the chat may show before the code", shows(secret))
        enter(CODE)
        awaitShown(secret)
    }

    private fun leaveAndComeBack() {
        device.pressHome()
        compose.waitUntil(TIMEOUT_MS) { !ChatLock.open }
        tasks.first { it.taskInfo?.topActivity?.className == ThreadActivity::class.java.name }.moveToFront()
    }

    @Test
    fun aLockedChatAsksAgainAfterLeavingTheApp() = ScreenRecording.of("locked-chat-leaving-the-app") {
        val intent = Intent(context, ThreadActivity::class.java).putExtra(THREAD_ID, sms.threadId)
        ActivityScenario.launch<ThreadActivity>(intent).use {
            awaitShown(codePage)
            enter("0000")
            awaitShown(hasText(text(R.string.chat_code_wrong)))
            compose.onNode(hasContentDescription(text(R.string.chat_code))).performTextClearance()
            opensAfterItsCode()

            leaveAndComeBack()
            awaitShown(codePage)
            Screenshots.capture("locked-chat-code")
            opensAfterItsCode()

            // Going back from the code leaves the chat too, instead of showing it.
            leaveAndComeBack()
            awaitShown(codePage)
            // The first press may only close the keyboard.
            compose.waitUntil(TIMEOUT_MS) { !shows(codePage) || (device.pressBack() && !shows(codePage)) }
            assertFalse(shows(secret))
        }
    }

    private fun incoming(message: ProviderSms) = MessagingEvent.IncomingMessage(
        message.threadId, message.id, isMms = false, isSpam = false, message.address, senderName = message.address, message.body,
    )

    /** It is heard, but neither its message nor a failure to send in it reaches the tray. */
    @Test
    fun aLockedChatPostsNoNotification() {
        val other = ProviderSms(context, uniqueTestNumber(), "Not locked", read = true)
        try {
            assertEquals(AttentionDecision.PlayIncomingSound(sms.threadId), MessagingEvents.publish(incoming(sms)))
            val failure = MessagingEvent.SendFailed(sms.threadId, sms.id, isMms = false, recipientName = sms.address, reason = "No service")
            assertEquals(AttentionDecision.Suppress, MessagingEvents.publish(failure))
            // The tray changes in order, so anything of the locked chat would be there before this one.
            MessagingEvents.publish(incoming(other))
            compose.waitUntil(TIMEOUT_MS) { posts(other) }
            assertFalse("The locked chat is in the tray", posts(sms))
        } finally {
            notifications.cancel(other.threadId.hashCode())
            context.shortcutHelper.removeShortcutForThread(other.threadId)
            other.delete()
        }
    }

    /** One dot on the navigation until the locked chats are read; their list counts like the inbox. */
    @Test
    fun aDotSaysThatALockedChatHasSomethingNew() = ScreenRecording.of("locked-chat-dot") {
        val dot = hasContentDescription(text(R.string.locked_chats_unread))
        val repository = ConversationRepository.from(context)
        ActivityScenario.launch(MainActivity::class.java).use { inbox ->
            awaitShown(hasText(text(R.string.messages)))
            repository.markThreadUnread(sms.threadId)
            awaitShown(dot)
            assertEquals(1, compose.onAllNodes(dot, useUnmergedTree = true).fetchSemanticsNodes().size)
            assertFalse("The inbox shows the locked chat", shows(secret))
            Screenshots.capture("locked-chat-dot")

            ChatLock.open = true
            inbox.onActivity { it.startActivity(LockedChatsActivity.intent(it)) }
            awaitShown(hasContentDescription(context.quantity(R.plurals.inbox_row_unread, 1), substring = true))
            Screenshots.capture("locked-chats-unread")
            device.pressBack()
            repository.markThreadRead(sms.threadId)
            compose.waitUntil(TIMEOUT_MS) { shows(hasText(text(R.string.messages))) && !shows(dot) }
        }
    }

    /** The chat closes as it is locked, so the inbox behind it is what says so, in its own snackbar. */
    @Test
    fun lockingAChatIsSaidInTheInbox() = ScreenRecording.of("locking-a-chat") {
        lock.unlock(setOf(sms.threadId))
        ActivityScenario.launch(MainActivity::class.java).use { inbox ->
            awaitShown(hasText(text(R.string.messages)))
            inbox.onActivity { it.startActivity(Intent(it, ThreadActivity::class.java).putExtra(THREAD_ID, sms.threadId)) }
            awaitShown(secret and hasAnyAncestor(hasTestTag(THREAD_LIST_TAG)))
            compose.onNodeWithContentDescription(text(com.afsh.commons.R.string.more_options)).performClick()
            awaitShown(hasText(text(R.string.lock_chat)))
            compose.onNodeWithText(text(R.string.lock_chat)).performClick()
            awaitShown(hasText(text(R.string.chat_locked)))
            Screenshots.capture("locking-a-chat")
            assertTrue(lock.isLocked(sms.threadId))
        }
    }

    @Test
    fun changingTheCodeIsAtTheTopOfTheLockedChats() {
        ChatLock.open = true
        ActivityScenario.launch(LockedChatsActivity::class.java).use {
            awaitShown(secret)
            compose.onNode(hasText(text(R.string.chat_code_change)) and hasClickAction()).assertIsDisplayed()
            Screenshots.capture("locked-chats")
        }
        assertTrue("Leaving the list locks it again", !ChatLock.open)
    }

    private fun posts(message: ProviderSms) = notifications.activeNotifications.any { it.id == message.threadId.hashCode() }

    private companion object {
        const val SECRET = "The surprise party is on Friday"
        const val CODE = "2468"
        const val TIMEOUT_MS = 15_000L
    }
}
