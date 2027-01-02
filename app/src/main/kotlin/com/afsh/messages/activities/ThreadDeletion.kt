package com.afsh.messages.activities

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.lifecycle.lifecycleScope
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.RecycleBinRepository
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.helpers.deleteConversation
import com.afsh.messages.helpers.unpinDeleted
import com.afsh.messages.models.Message
import com.afsh.messages.ui.components.confirm
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Deleting and restoring messages and the whole conversation. Deletions wait for their Undo in [UndoDeletion],
 * which commits them; the timeline hides them meanwhile.
 */
internal class ThreadDeletion(private val visit: ThreadVisit) {
    private val activity get() = visit.activity
    private val holder get() = visit.holder
    private val recycleBin by lazy { RecycleBinRepository.from(activity) }

    /**
     * Deletion Undo from [UndoDeletion], shown in the timeline's snackbar host above the composer.
     * UndoDeletion's own timer commits; this only offers the Undo.
     */
    fun showUndo(message: Int, durationMs: Int, onUndo: () -> Unit): () -> Unit =
        showUndo(activity.getString(message), durationMs, onUndo)

    /** Undo for any action in the thread, in the same snackbar host; [onUndo] runs only when tapped. */
    fun showUndo(message: String, durationMs: Int, onUndo: () -> Unit): () -> Unit {
        val job = activity.lifecycleScope.launch {
            activity.snackbarHost.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(durationMs.toLong()) {
                activity.snackbarHost.showSnackbar(
                    message = message,
                    actionLabel = activity.getString(com.afsh.commons.R.string.undo),
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
        return { job.cancel() }
    }

    /** A deletion committed: the Recycle Bin shows what is left. */
    fun refreshAfterDeletion() {
        if (visit.isRecycleBin) visit.loader.loadCached {}
    }

    /** Deletes [messages] after the Undo window, or restores them [fromRecycleBin] at once. */
    fun deleteMessages(messages: List<Message>, toRecycleBin: Boolean, fromRecycleBin: Boolean) {
        if (fromRecycleBin) {
            delete(messages, toRecycleBin, fromRecycleBin = true)
            activity.runOnUiThread {
                holder.clearSelection()
                afterDeletion()
            }
            return
        }
        val ids = messages.map { it.getStableId() }.toSet()
        activity.runOnUiThread {
            UndoDeletion.messages.addAll(ids)
            visit.threadItems = visit.repository.items()
            holder.clearSelection()
            visit.publish()
            UndoDeletion.offer(
                activity,
                undo = {
                    UndoDeletion.messages.removeAll(ids)
                    if (visit.isCurrent()) visit.refreshTimeline()
                },
                commit = { delete(messages, toRecycleBin, fromRecycleBin = false) },
                completed = {
                    UndoDeletion.messages.removeAll(ids)
                    if (visit.isCurrent() && !activity.isDestroyed && !activity.isFinishing) afterDeletion()
                },
            )
        }
    }

    private fun afterDeletion() {
        if (visit.data.isEmpty) activity.finish() else visit.loader.loadFromProvider {}
    }

    /** Blocking. */
    private fun delete(messages: List<Message>, toRecycleBin: Boolean, fromRecycleBin: Boolean) {
        if (!fromRecycleBin) activity.config.unpinDeleted(messages)
        if (visit.repository.delete(messages, toRecycleBin, fromRecycleBin, visit.conversation)) {
            visit.loader.syncActiveThread()
        }
    }

    /** Deletes the whole conversation after its Undo: into the bin when that is on, and from the bin for good. */
    fun askDeleteConversation() {
        if (visit.threadId in UndoDeletion.threads) return
        val toBin = !visit.isRecycleBin && RecycleBinRepository.takes(activity, visit.threadId)
        activity.confirm(
            title = activity.resources.getQuantityString(R.plurals.delete_conversations_title, 1, 1),
            explanation = activity.resources.getQuantityString(
                if (toBin) R.plurals.delete_conversations_to_bin_text else R.plurals.delete_conversations_forever_text,
                1,
            ),
            confirmLabel = activity.getString(if (toBin) com.afsh.commons.R.string.delete else R.string.delete_forever),
            destructive = !toBin,
        ) {
            val deletedThread = visit.threadId
            UndoDeletion.threads.add(deletedThread)
            visit.refreshTimeline()
            visit.showFacts()
            UndoDeletion.offer(
                activity,
                undo = {
                    UndoDeletion.threads.remove(deletedThread)
                    if (visit.isCurrent()) {
                        visit.refreshTimeline()
                        visit.showFacts()
                    }
                },
                commit = {
                    if (visit.isRecycleBin) {
                        recycleBin.emptyConversation(deletedThread)
                    } else {
                        activity.deleteConversation(deletedThread, toBin)
                    }
                },
                completed = {
                    UndoDeletion.threads.remove(deletedThread)
                    MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
                    if (visit.isCurrent() && !activity.isDestroyed) activity.finish()
                },
            )
            MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
        }
    }

    fun askRestoreConversation() {
        activity.confirm(
            title = activity.getString(R.string.restore_conversation_title),
            explanation = activity.getString(R.string.restore_conversation_text),
            confirmLabel = activity.getString(R.string.restore),
        ) {
            ensureBackgroundThread {
                recycleBin.restoreConversation(visit.threadId)
                activity.runOnUiThread {
                    MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
                    activity.finish()
                }
            }
        }
    }
}
