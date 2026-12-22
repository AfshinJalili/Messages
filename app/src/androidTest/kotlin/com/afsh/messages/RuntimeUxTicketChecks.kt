package com.afsh.messages

import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.os.SystemClock
import android.provider.Telephony
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.activities.MainActivity
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.extensions.*
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_NUMBER
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.TelephonyReader
import com.afsh.messages.models.ThreadItem.ThreadUnreadSeparator
import com.afsh.messages.ui.thread.THREAD_JUMP_TAG
import com.afsh.messages.ui.thread.THREAD_LIST_TAG
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Inserts only disposable local provider rows; never sends SMS/MMS. Requires the default SMS role. */
@RunWith(AndroidJUnit4::class)
class RuntimeUxTicketChecks {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val rows = mutableListOf<android.net.Uri>()

    private fun sms(phone: String, threadId: Long, read: Boolean, index: Int): Long {
        val id = context.insertNewSMS(phone, "", "Ticket fixture $index\n".repeat(6),
            System.currentTimeMillis() + index * 1000L, if (read) 1 else 0,
            threadId, Telephony.Sms.MESSAGE_TYPE_INBOX, -1)
        rows.add(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id))
        return id
    }

    private fun cleanup(threadId: Long) {
        rows.forEach { uri ->
            context.contentResolver.delete(uri, null, null)
        }
        rows.clear()
        context.messagesDB.deleteThreadMessages(threadId)
        context.conversationsDB.deleteThreadId(threadId)
    }

    private fun awaitCondition(message: String, diagnostics: () -> String = { "" }, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10000
        while (SystemClock.elapsedRealtime() < deadline) {
            // The compose rule owns the frame clock; without this, Compose effects never get a frame.
            compose.waitForIdle()
            if (condition()) return
            SystemClock.sleep(50)
        }
        assertTrue("$message; ${diagnostics()}", condition())
    }

    /**
     * A provider row written behind the app's back, then the reconcile request a receiver would publish, reaches
     * the open inbox row's unread count. It does not run SmsReceiver (only the system may send SMS_DELIVER) and
     * reads the row, not the navigation badge.
     */
    @Test fun msg14_reconcileAfterAProviderInsertUpdatesTheOpenInboxRow() {
        val phone = "555${System.currentTimeMillis() % 100000000}14"
        val threadId = context.getThreadId(phone)
        try {
            check(sms(phone, threadId, true, 0) > 0)
            val fixture = checkNotNull(ConversationRepository.from(context).conversation(threadId))
            check(fixture.read && fixture.unreadCount == 0)
            ConversationRepository.from(context).insertOrUpdate(fixture)
            ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use { scenario ->
                awaitCondition("Read fixture appears") {
                    scenario.read { activity -> activity.inboxRows.any { it.threadId == threadId && it.conversation.read } }
                }
                repeat(2) { index ->
                    sms(phone, threadId, false, index + 1)
                    MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
                    var detail = ""
                    awaitCondition("Inbound count ${index + 1} reaches visible inbox", {
                        "$detail; provider=${ConversationRepository.from(context).unreadCountsByThread()[threadId]}; cached=${context.conversationsDB.getConversationWithThreadId(threadId)?.unreadCount}"
                    }) {
                        val row = scenario.read { activity -> activity.inboxRows.singleOrNull { it.threadId == threadId }?.conversation }
                        detail = "row=${row?.read}/${row?.unreadCount}"
                        row?.read == false && row.unreadCount == index + 1
                    }
                }
            }
        } finally { cleanup(threadId) }
    }

    @Test fun msg15And16_openAtFirstUnreadAndMarkReadAtBottom() {
        val phone = "555${System.currentTimeMillis() % 100000000}15"
        val threadId = context.getThreadId(phone)
        try {
            repeat(35) { sms(phone, threadId, true, it) }
            repeat(12) { sms(phone, threadId, false, 35 + it) }
            ConversationRepository.from(context).conversation(threadId)?.let { ConversationRepository.from(context).insertOrUpdate(it) }
            val intent = Intent(context, ThreadActivity::class.java)
                .putExtra(THREAD_ID, threadId).putExtra(THREAD_NUMBER, phone).putExtra(THREAD_TITLE, "Scroll fixture")
            ActivityScenario.launch<ThreadActivity>(intent).use { scenario ->
                awaitCondition("Thread loads history") { scenario.read { it.timelineItems.size > 30 } }
                awaitCondition("Many unreads open at first unread, not bottom") {
                    scenario.read { it.timelineItems.isNotEmpty() && !it.timelineSettledAtBottom }
                }
                assertEquals(12, ConversationRepository.from(context).unreadCountsByThread()[threadId])
                val size = scenario.read { it.timelineItems.size }
                // The timeline is newest-first, so the oldest rows are at the far end.
                compose.onNodeWithTag(THREAD_LIST_TAG).performScrollToIndex(size - 4)
                instrumentation.waitForIdleSync()
            }
            val remainingAfterMidScrollLeave = ConversationRepository.from(context).unreadCountsByThread()[threadId] ?: 0
            assertEquals("Leaving mid-thread preserves all unreads", 12, remainingAfterMidScrollLeave)

            ActivityScenario.launch<ThreadActivity>(intent).use { scenario ->
                awaitCondition("Thread reloads") { scenario.read { it.timelineItems.size > 30 } }
                awaitCondition("Opens at the first unread, away from the bottom") { scenario.read { !it.timelineSettledAtBottom } }
                compose.onNodeWithTag(THREAD_JUMP_TAG).performClick()
                awaitCondition("Jump to latest marks the whole thread read") {
                    scenario.read { it.timelineSettledAtBottom } && (ConversationRepository.from(context).unreadCountsByThread()[threadId] ?: 0) == 0
                }
            }
            assertEquals(0, context.conversationsDB.getConversationWithThreadId(threadId)?.unreadCount)
        } finally { cleanup(threadId) }
    }

    @Test fun msg15_singleScreenUnreadClearsOnlyItsNotification() {
        val phone = "555${System.currentTimeMillis() % 100000000}17"
        val threadId = context.getThreadId(phone)
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        val channelId = "ticket-scroll-check"
        val otherNotificationId = Int.MIN_VALUE + 17
        check(manager.activeNotifications.none { it.id == otherNotificationId })
        manager.createNotificationChannel(android.app.NotificationChannel(channelId, "Scroll test", android.app.NotificationManager.IMPORTANCE_LOW))
        try {
            repeat(30) { sms(phone, threadId, true, it) }
            val intent = Intent(context, ThreadActivity::class.java)
                .putExtra(THREAD_ID, threadId).putExtra(THREAD_NUMBER, phone).putExtra(THREAD_TITLE, "Unread scroll test")
            ActivityScenario.launch<ThreadActivity>(intent).use { scenario ->
                awaitCondition("Read history loads") { scenario.read { it.timelineItems.size >= 30 } }
                val size = scenario.read { it.timelineItems.size }
                compose.onNodeWithTag(THREAD_LIST_TAG).performScrollToIndex(size - 3)
                instrumentation.waitForIdleSync()
                compose.onNodeWithTag(THREAD_JUMP_TAG).assertExists("History navigation arrow remains available")
                compose.onNode(hasContentDescription(context.getString(R.string.scroll_to_latest_message)))
                    .assertExists("Read history has no unread counter")
                val newId = sms(phone, threadId, false, 30)
                MessagingEvents.publish(
                    MessagingEvent.IncomingMessage(
                        threadId = threadId,
                        messageId = newId,
                        isMms = false,
                        isSpam = false,
                        address = phone,
                        senderName = "Unread scroll test",
                        body = "msg 30",
                    )
                )
                awaitCondition("One unread message shows a count") {
                    compose.onAllNodes(hasContentDescription(context.getString(R.string.scroll_to_unread_messages, 1)))
                        .fetchSemanticsNodes().isNotEmpty()
                }
                val notification = android.app.Notification.Builder(context, channelId)
                    .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Scroll test fixture").build()
                manager.notify(threadId.hashCode(), notification)
                manager.notify(otherNotificationId, notification)
                awaitCondition("Both test notifications are present") {
                    manager.activeNotifications.map { it.id }.containsAll(listOf(threadId.hashCode(), otherNotificationId))
                }
                Screenshots.capture("msg15-unread-fab")
                compose.onNodeWithTag(THREAD_JUMP_TAG).performClick()
                awaitCondition("A single tap reaches bottom, reads the visible message and removes the divider") {
                    val reached = scenario.read { it.timelineSettledAtBottom && !it.timelineItems.contains(ThreadUnreadSeparator) }
                    reached && (ConversationRepository.from(context).unreadCountsByThread()[threadId] ?: 0) == 0 &&
                        compose.onAllNodes(hasContentDescription(context.getString(R.string.scroll_to_unread_messages, 1))).fetchSemanticsNodes().isEmpty()
                }
                assertTrue(manager.activeNotifications.none { it.id == threadId.hashCode() })
                assertTrue("Unrelated notification is preserved", manager.activeNotifications.any { it.id == otherNotificationId })
                Screenshots.capture("msg15-at-bottom")
            }
        } finally {
            manager.cancel(threadId.hashCode())
            manager.cancel(otherNotificationId)
            manager.deleteNotificationChannel(channelId)
            cleanup(threadId)
        }
    }

    @Test fun msg16_selectedSmsAndMmsReadPreservesUnseenRows() {
        val phone = "555${System.currentTimeMillis() % 100000000}16"
        val threadId = context.getThreadId(phone)
        try {
            val visibleId = sms(phone, threadId, false, 0)
            val unseenId = sms(phone, threadId, false, 1)
            val mmsUri = checkNotNull(context.contentResolver.insert(Telephony.Mms.CONTENT_URI, ContentValues().apply {
                put(Telephony.Mms.THREAD_ID, threadId)
                put(Telephony.Mms.DATE, System.currentTimeMillis() / 1000)
                put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
                put(Telephony.Mms.READ, 0)
                put(Telephony.Mms.SEEN, 0)
                put(Telephony.Mms.MESSAGE_TYPE, 132)
                put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related")
            }))
            rows.add(mmsUri)
            val smsMessages = TelephonyReader(context).getMessages(threadId).filterNot { it.isMMS }
            val visible = smsMessages.single { it.id == visibleId }
            val unseen = smsMessages.single { it.id == unseenId }
            context.messagesDB.insertMessages(listOf(visible, unseen))
            ConversationRepository.from(context).conversation(threadId)?.let { ConversationRepository.from(context).insertOrUpdate(it) }
            val mms = visible.copy(id = ContentUris.parseId(mmsUri), isMMS = true)
            ConversationRepository.from(context).markVisibleMessagesRead(threadId, listOf(visible, mms))
            assertEquals(1, ConversationRepository.from(context).unreadCountsByThread()[threadId])
            assertEquals(1, context.conversationsDB.getConversationWithThreadId(threadId)?.unreadCount)
            assertFalse(TelephonyReader(context).getMessages(threadId).single { it.id == unseenId && !it.isMMS }.read)
            assertFalse(context.messagesDB.getThreadMessages(threadId).single { it.id == unseenId }.read)
        } finally { cleanup(threadId) }
    }
}
