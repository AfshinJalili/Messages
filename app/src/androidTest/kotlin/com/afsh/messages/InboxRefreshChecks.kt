package com.afsh.messages

import android.os.SystemClock
import androidx.room.InvalidationTracker
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/**
 * Every write to conversations re-runs the inbox query and rebuilds the list on the main thread,
 * so refreshing unread counts must write nothing when nothing changed, and one batch when it did.
 * The sync runs on this thread against an in-memory database, so every invalidation counted is its own.
 */
@RunWith(AndroidJUnit4::class)
class InboxRefreshChecks {
    @Test
    fun unreadRefreshWritesOnlyWhatChanged() = withInMemoryDatabase { database ->
        // No Telephony thread has this id, so Telephony's unread count for it is zero.
        val threadId = Long.MAX_VALUE - 7
        database.ConversationsDao().insertOrUpdate(fixtureConversation(threadId, "Refresh fixture", phone = "5550100777"))
        val repository = conversationRepository(database)
        val invalidations = AtomicInteger()
        val observer = object : InvalidationTracker.Observer("conversations") {
            override fun onInvalidated(tables: Set<String>) {
                invalidations.incrementAndGet()
            }
        }
        val tracker = database.invalidationTracker
        tracker.addObserver(observer)
        try {
            settle(tracker)
            invalidations.set(0)

            // Room agrees with Telephony: nothing to write.
            repository.syncUnreadCounts(listOf(threadId))
            settle(tracker)
            check(invalidations.get() == 0) { "An unchanged refresh wrote ${invalidations.get()} times" }

            // Room is stale: one batch brings it to Telephony's zero.
            database.ConversationsDao().updateUnreadCount(threadId, 3)
            settle(tracker)
            invalidations.set(0)
            repository.syncUnreadCounts(listOf(threadId))
            check(database.ConversationsDao().getConversationWithThreadId(threadId)?.unreadCount == 0) { "The stale count was not corrected" }
            settle(tracker)
            check(invalidations.get() == 1) { "A one-row change notified ${invalidations.get()} times" }
        } finally {
            tracker.removeObserver(observer)
        }
    }

    /** Room reports invalidations asynchronously; flush them before counting. */
    private fun settle(tracker: InvalidationTracker) {
        tracker.refreshVersionsSync()
        SystemClock.sleep(POLL_MS)
    }

    private companion object {
        const val POLL_MS = 50L
    }
}
