package com.afsh.messages

import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Telephony
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.extensions.insertNewSMS
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_NUMBER
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.ui.thread.THREAD_LIST_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pulling up at the bottom of a conversation opens the next unread one in place; a short pull springs
 * back. Inserts only disposable local provider rows; never sends SMS. Requires the default SMS role.
 */
@RunWith(AndroidJUnit4::class)
class NextUnreadPullChecks {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val rows = mutableListOf<Uri>()

    private fun sms(phone: String, threadId: Long, read: Boolean, index: Int) {
        val id = context.insertNewSMS(
            phone, "", "Pull fixture $index", System.currentTimeMillis() + index * 1000L,
            if (read) 1 else 0, threadId, Telephony.Sms.MESSAGE_TYPE_INBOX, -1,
        )
        rows += ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id)
    }

    private fun cache(threadId: Long) {
        val repository = ConversationRepository.from(context)
        repository.conversation(threadId)?.let(repository::insertOrUpdate)
    }

    private fun cleanup(vararg threadIds: Long) {
        rows.forEach { context.contentResolver.delete(it, null, null) }
        rows.clear()
        threadIds.forEach {
            context.messagesDB.deleteThreadMessages(it)
            context.conversationsDB.deleteThreadId(it)
        }
    }

    private fun awaitCondition(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (SystemClock.elapsedRealtime() < deadline) {
            compose.waitForIdle()
            if (condition()) return
            SystemClock.sleep(50)
        }
        assertTrue(message, condition())
    }

    @Test
    fun pullingUpAtTheBottomOpensTheNextUnreadConversation() {
        val stamp = System.currentTimeMillis() % 10_000_000
        val readPhone = "555${stamp}31"
        val unreadPhone = "555${stamp}32"
        val readThread = context.getThreadId(readPhone)
        val unreadThread = context.getThreadId(unreadPhone)
        try {
            repeat(3) { sms(readPhone, readThread, read = true, index = it) }
            repeat(2) { sms(unreadPhone, unreadThread, read = false, index = 10 + it) }
            cache(readThread)
            cache(unreadThread)
            val intent = Intent(context, ThreadActivity::class.java)
                .putExtra(THREAD_ID, readThread).putExtra(THREAD_NUMBER, readPhone).putExtra(THREAD_TITLE, "Read fixture")
            ActivityScenario.launch<ThreadActivity>(intent).use { scenario ->
                awaitCondition("thread loads and settles at the bottom") {
                    scenario.read { it.timelineItems.isNotEmpty() && it.timelineSettledAtBottom }
                }
                var next: Long? = null
                awaitCondition("a next unread conversation is offered") {
                    next = scenario.read { it.nextUnreadThreadId }
                    next != null
                }

                // A short pull does not arm: the same conversation stays.
                compose.onNodeWithTag(THREAD_LIST_TAG).performTouchInput {
                    swipeUp(startY = bottom - 10f, endY = bottom - 10f - 40f * density, durationMillis = 300)
                }
                compose.waitForIdle()
                assertEquals(readThread, scenario.read { it.shownThreadId })

                // A long, slow pull arms it; letting go opens the advertised conversation in place.
                compose.onNodeWithTag(THREAD_LIST_TAG).performTouchInput {
                    swipeUp(startY = bottom - 10f, endY = top + 10f, durationMillis = 900)
                }
                awaitCondition("the pull opens the next unread conversation") {
                    scenario.read { it.shownThreadId } == next
                }
            }
        } finally {
            cleanup(readThread, unreadThread)
        }
    }
}
