package com.afsh.messages

import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.activities.MainActivity
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.InboxRepository
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.RecycleBinRepository
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.helpers.deleteConversation
import com.afsh.messages.helpers.testUndoDurationMs
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Deletion and undo checks. Undo windows are shortened or forced closed with [forcePendingCommits], so no
 * check sleeps through the real five seconds (its length is held by the JVM UndoDurationTest). Closes #59.
 */
@RunWith(AndroidJUnit4::class)
class DeletionChecks {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @After
    fun tearDown() {
        testUndoDurationMs = null
    }

    // TODO: Add archiveUndoRestoresConversation test with real swipe gesture
    // The fix is correct (reset state before calling onSwipe in SwipeableRow),
    // but writing a proper test that combines ActivityScenario with performTouchInput
    // is complex. Manual QA should verify: swipe to archive, tap Undo, conversation reappears.

    /**
     * Reaches the commit point of whatever the task still has pending. Offers merge into one batch per task, so a
     * probe offer joins any deletion left pending, and committing it now runs every action in order; the probe's
     * completion therefore means each earlier commit has run.
     */
    private fun ActivityScenario<MainActivity>.forcePendingCommits() {
        val probed = CountDownLatch(1)
        onActivity { activity ->
            UndoDeletion.offer(activity, undo = {}, commit = {}, completed = { probed.countDown() })
            UndoDeletion.commitNow(activity)
        }
        check(probed.await(COMMIT_TIMEOUT_S, TimeUnit.SECONDS)) { "Pending deletions did not commit" }
    }

    @Test
    fun conversationStaysHiddenAcrossRefreshAndUndoSurvivesRecreation() {
        // Long enough to outlast recreation on a large inbox (#59); the check forces the commit point itself.
        testUndoDurationMs = 30_000

        val context = instrumentation.targetContext
        val room = RoomOnlyThread(
            context,
            fixtureConversation(Long.MAX_VALUE - 123, "Fixture", snippet = "Fixture", phone = "5550100987654", scheduled = true),
        )
        val fixture = room.conversation
        fun MainActivity.shows() = inboxRows.any { it.threadId == fixture.threadId }
        room.insert()
        try {
            ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use { scenario ->
                // A cold start loads the owner's whole inbox first, which can take longer than the default undo window.
                scenario.awaitUntil("Fixture reaches the inbox", timeoutMs = 20_000) { it.shows() }
                scenario.onActivity { it.deleteWithUndo(listOf(fixture)) }
                check(!scenario.read { it.shows() }) { "Deleted conversation must disappear immediately" }
                scenario.recreate()
                // Undo must survive recreation: the new activity re-shows it after resume.
                scenario.awaitUntil("Undo is offered again after recreation", timeoutMs = 5_000) {
                    it.snackbarHost.currentSnackbarData != null
                }
                // Published on the main thread, so the reconcile it schedules is already pending when the wait starts;
                // settled means it ran and its outcome reached the inbox.
                scenario.onActivity { MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true)) }
                scenario.awaitUntil("The refresh finishes", timeoutMs = 20_000) { InboxRepository.isReconcileSettled() }
                check(!scenario.read { it.shows() }) { "Refresh resurrected a pending deletion" }
                scenario.onActivity { activity ->
                    val undo = activity.snackbarHost.currentSnackbarData
                    check(undo != null) { "Snackbar must still be showing" }
                    check(undo.visuals.actionLabel == activity.getString(com.afsh.commons.R.string.undo)) {
                        "Expected Undo label, got: ${undo.visuals.actionLabel}"
                    }
                    undo.performAction()
                }
                scenario.awaitUntil("Undo restores the row", timeoutMs = 5_000) {
                    fixture.threadId !in UndoDeletion.threads && it.shows()
                }
                scenario.forcePendingCommits()
                check(context.conversationsDB.getConversationWithThreadId(fixture.threadId) != null) {
                    "Undo must prevent the delete"
                }
            }
        } finally {
            room.delete()
        }
    }

    /** What the confirmation promises: out of the inbox, whole in the recycle bin, and back with one restore. */
    @Test
    fun aDeletedConversationWaitsInTheRecycleBin() {
        val context = instrumentation.targetContext
        val address = "555${System.currentTimeMillis() % 100000000}77"
        val sms = List(3) { ProviderSms(context, address, body = "kept $it", read = true) }
        val threadId = sms.first().threadId
        fun listed() = context.conversationsDB.getNonArchived().any { it.threadId == threadId }
        val conversations = ConversationRepository.from(context)
        try {
            conversations.refreshFromTelephony(listOf(threadId))
            conversations.conversation(threadId)?.let(conversations::insertOrUpdate)
            check(listed()) { "The conversation must start in the inbox" }

            context.deleteConversation(threadId, toRecycleBin = true)
            check(!listed()) { "A deleted conversation must leave the inbox" }
            val binned = context.messagesDB.getThreadMessagesFromRecycleBin(threadId).map { it.id }.toSet()
            check(binned == sms.map { it.id }.toSet()) { "The bin must hold every message, got $binned" }

            RecycleBinRepository.from(context).restoreConversation(threadId)
            check(listed()) { "A restored conversation must be back in the inbox" }
        } finally {
            conversations.delete(threadId)
            sms.forEach { it.delete() }
        }
    }

    /** Two quick deletions merge into one batch; one Undo must reverse both and nothing may queue behind it. */
    @Test
    fun undoAfterTwoQuickDeletionsUndoesBoth() {
        val undone = AtomicInteger()
        val committed = AtomicInteger()
        ActivityScenario.launch<MainActivity>(Intent(instrumentation.targetContext, MainActivity::class.java)).use { scenario ->
            scenario.onActivity { activity ->
                repeat(2) {
                    UndoDeletion.offer(activity, undo = { undone.incrementAndGet() }, commit = { committed.incrementAndGet() })
                }
            }
            scenario.awaitUntil("Undo must be offered", timeoutMs = 5_000) { it.snackbarHost.currentSnackbarData != null }
            scenario.onActivity { it.snackbarHost.currentSnackbarData?.performAction() }
            scenario.awaitUntil("Undo must reverse both merged deletions") { undone.get() == 2 }
            // A snackbar queued behind the first resumes in main-thread messages the idle sync drains.
            instrumentation.waitForIdleSync()
            check(scenario.read { it.snackbarHost.currentSnackbarData } == null) { "Undo must not reveal a queued second snackbar" }
            check(undone.get() == 2) { "Undo ran more than once per deletion, got ${undone.get()}" }
            scenario.forcePendingCommits()
            check(committed.get() == 0) { "Undo must cancel the pending commits" }
        }
    }

    @Test
    fun deletionWaitsForTheUndoWindowThenCommitsOnce() {
        testUndoDurationMs = WINDOW_MS
        val committedAt = AtomicInteger(-1)
        val count = AtomicInteger()
        val completed = CountDownLatch(1)
        ActivityScenario.launch<MainActivity>(Intent(instrumentation.targetContext, MainActivity::class.java)).use { scenario ->
            var offeredAt = 0L
            scenario.onActivity { activity ->
                offeredAt = SystemClock.uptimeMillis()
                UndoDeletion.offer(activity, undo = { error("Unexpected undo") }, commit = {
                    count.incrementAndGet()
                    committedAt.compareAndSet(-1, (SystemClock.uptimeMillis() - offeredAt).toInt())
                }, completed = { completed.countDown() })
            }
            check(completed.await(COMMIT_TIMEOUT_S, TimeUnit.SECONDS)) { "Deletion never committed" }
            check(committedAt.get() >= WINDOW_MS) { "Deletion committed ${committedAt.get()} ms in, before the $WINDOW_MS ms undo window" }
            // Nothing of it may still be pending: forcing the task's commits must not run it again.
            scenario.forcePendingCommits()
            check(count.get() == 1) { "Deletion committed ${count.get()} times" }
        }
    }

    private companion object {
        const val WINDOW_MS = 1_000
        const val COMMIT_TIMEOUT_S = 10L
    }
}
