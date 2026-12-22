package com.afsh.messages.helpers

import android.content.Context
import com.afsh.commons.extensions.showErrorToast
import com.afsh.commons.helpers.MONTH_SECONDS
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.deleteMessage
import com.afsh.messages.extensions.deleteScheduledMessage
import com.afsh.messages.extensions.getMessagesDB
import com.afsh.messages.interfaces.MessagesDao
import com.afsh.messages.messaging.cancelScheduleSendPendingIntent
import com.afsh.messages.models.Message
import com.afsh.messages.models.RecycleBinMessage

/**
 * Owns the recycle bin: soft-deleting messages, restoring them, and erasing them for good.
 *
 * A message in the bin keeps its Room row; the bin only holds its id, its transport and the time it
 * was binned (`deleted_ts`, from [clock]). Every move or restore refreshes the conversation's preview so the
 * inbox never shows a binned message. Erasing goes through [deleteMessage], which removes the
 * message from Telephony and Room.
 */
class RecycleBinRepository(
    private val dao: MessagesDao,
    private val deleteMessage: (id: Long, isMms: Boolean) -> Unit,
    private val refreshPreview: (threadId: Long) -> Unit,
    private val loadConversation: (threadId: Long) -> List<Message>,
    private val dropScheduled: (messageId: Long) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onError: (Exception) -> Unit = {},
) {

    /** Bins message [messageId] of its transport: SMS and MMS ids overlap. */
    fun moveToRecycleBin(messageId: Long, isMms: Boolean) {
        try {
            val threadId = dao.getThreadIdForMessage(messageId, isMms)
            dao.insertRecycleBinEntry(RecycleBinMessage(messageId, isMms, clock()))
            if (threadId != null) refreshPreview(threadId)
        } catch (e: Exception) {
            onError(e)
        }
    }

    /**
     * Blocking. Bins every message of [threadId]. Room caches only the newest ones and the bin needs their rows, so
     * the rest are stored first. Scheduled messages are cancelled: they are not history to bring back. False when
     * that leaves nothing to keep, so the conversation itself still has to go.
     */
    fun moveConversationToRecycleBin(threadId: Long): Boolean {
        val (scheduled, messages) = loadConversation(threadId).partition { it.isScheduled }
        scheduled.forEach { dropScheduled(it.id) }
        dao.insertMessages(messages)
        val now = clock()
        dao.insertRecycleBinEntries(messages.map { RecycleBinMessage(it.id, it.isMMS, now) })
        refreshPreview(threadId)
        return messages.isNotEmpty()
    }

    fun restore(messageId: Long, isMms: Boolean) {
        try {
            val threadId = dao.getThreadIdForMessage(messageId, isMms)
            dao.deleteFromRecycleBin(messageId, isMms)
            if (threadId != null) refreshPreview(threadId)
        } catch (e: Exception) {
            onError(e)
        }
    }

    /** Takes every binned message of [threadId] out of the bin. */
    fun restoreConversation(threadId: Long) {
        dao.deleteThreadMessagesFromRecycleBin(threadId)
        refreshPreview(threadId)
    }

    /** Erases every binned message of [threadId] for good. */
    fun emptyConversation(threadId: Long) {
        dao.getThreadMessagesFromRecycleBin(threadId).forEach { deleteMessage(it.id, it.isMMS) }
    }

    /** Erases every binned message for good. */
    fun emptyAll() {
        dao.getAllRecycleBinMessages().forEach { deleteMessage(it.id, it.isMMS) }
    }

    /** Erases messages binned more than [RETENTION_MS] ago. A failure leaves the bin as it is. */
    fun purgeExpired() {
        try {
            dao.getOldRecycleBinMessages(timestamp = clock() - RETENTION_MS)
                .forEach { deleteMessage(it.id, it.isMMS) }
        } catch (_: Exception) {
        }
    }

    companion object {
        /** How long a message stays in the bin before [purgeExpired] erases it: 30 days. */
        const val RETENTION_MS = MONTH_SECONDS * 1000L

        /**
         * Whether what is deleted from [threadId] goes to the bin. Never for a locked chat: the bin would show it
         * to anyone.
         */
        fun takes(context: Context, threadId: Long) =
            context.config.useRecycleBin && !ChatLock.from(context).isLocked(threadId)

        fun from(context: Context): RecycleBinRepository {
            val app = context.applicationContext
            return RecycleBinRepository(
                dao = app.getMessagesDB().MessagesDao(),
                deleteMessage = { id, isMms -> app.deleteMessage(id, isMms) },
                refreshPreview = { threadId -> ConversationPreview.refresh(app, threadId) },
                loadConversation = { threadId -> TelephonyReader(app).getMessages(threadId, limit = Int.MAX_VALUE) },
                dropScheduled = { id ->
                    app.deleteScheduledMessage(id)
                    app.cancelScheduleSendPendingIntent(id)
                },
                onError = { e -> app.showErrorToast(e) },
            )
        }
    }
}

/** Blocking. Deletes conversation [threadId]: into the recycle bin, or for good. */
fun Context.deleteConversation(threadId: Long, toRecycleBin: Boolean) {
    val kept = toRecycleBin && RecycleBinRepository.from(this).moveConversationToRecycleBin(threadId)
    if (!kept) ConversationRepository.from(this).delete(threadId)
}
