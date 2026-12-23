package com.afsh.messages

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.afsh.messages.activities.LockedChatsActivity
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.THREAD_ID
import org.junit.After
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
        notifications.cancel(sms.threadId.hashCode())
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

    @Test
    fun aLockedChatAsksAgainAfterLeavingTheApp() = ScreenRecording.of("locked-chat-leaving-the-app") {
        val intent = Intent(context, ThreadActivity::class.java).putExtra(THREAD_ID, sms.threadId)
        ActivityScenario.launch<ThreadActivity>(intent).use {
            awaitShown(codePage)
            enter("0000")
            awaitShown(hasText(text(R.string.chat_code_wrong)))
            compose.onNode(hasContentDescription(text(R.string.chat_code))).performTextClearance()
            opensAfterItsCode()

            device.pressHome()
            compose.waitUntil(TIMEOUT_MS) { !ChatLock.open }
            tasks.first { it.taskInfo.topActivity?.className == ThreadActivity::class.java.name }.moveToFront()
            awaitShown(codePage)
            Screenshots.capture("locked-chat-code")
            opensAfterItsCode()

            // Going back from the code leaves the chat too, instead of showing it.
            device.pressHome()
            compose.waitUntil(TIMEOUT_MS) { !ChatLock.open }
            tasks.first { it.taskInfo.topActivity?.className == ThreadActivity::class.java.name }.moveToFront()
            awaitShown(codePage)
            // The first press may only close the keyboard.
            compose.waitUntil(TIMEOUT_MS) { !shows(codePage) || (device.pressBack() && !shows(codePage)) }
            assertFalse(shows(secret))
        }
    }

    @Test
    fun theNotificationOfALockedChatOpensItBehindTheCode() = ScreenRecording.of("locked-chat-notification") {
        MessagingEvents.publish(
            MessagingEvent.IncomingMessage(
                sms.threadId, sms.id, isMms = false, isSpam = false, sms.address, senderName = sms.address, SECRET,
            ),
        )
        compose.waitUntil(TIMEOUT_MS) { posted() != null }
        val extras = checkNotNull(posted()).extras
        val written = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT)
            .joinToString { extras.getCharSequence(it).toString() }
        assertFalse("The notification says: $written", SECRET in written || sms.address in written)

        device.openNotification()
        val shown = device.wait(Until.findObject(By.textContains(text(R.string.new_message))), TIMEOUT_MS)
        Screenshots.capture("locked-chat-notification")
        checkNotNull(shown) { "The notification is not in the shade" }.click()
        opensAfterItsCode()
        Screenshots.capture("locked-chat-opened")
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

    private fun posted() = notifications.activeNotifications.find { it.id == sms.threadId.hashCode() }?.notification

    private companion object {
        const val SECRET = "The surprise party is on Friday"
        const val CODE = "2468"
        const val TIMEOUT_MS = 15_000L
    }
}
