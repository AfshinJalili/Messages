package com.afsh.messages.helpers

import android.content.Context
import com.afsh.commons.extensions.showErrorToast
import com.afsh.messages.extensions.getMessagesDB
import com.afsh.messages.interfaces.DraftsDao
import com.afsh.messages.models.Draft
import java.util.concurrent.Executors

/**
 * Owns the unsent text of each conversation, keyed by Telephony thread id. Reads never throw: a
 * failed read is an empty draft. A failed write is handed to [onError].
 */
class DraftsRepository(
    private val dao: DraftsDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onError: (Exception) -> Unit = {},
) {

    /** The draft text for [threadId], or "" when there is none. */
    fun get(threadId: Long): String =
        try {
            dao.getDraftById(threadId)?.body.orEmpty()
        } catch (_: Exception) {
            ""
        }

    /** Every draft, keyed by thread id. Empty when the read fails. */
    fun getAll(): Map<Long, String> =
        try {
            dao.getAll().associate { it.threadId to it.body }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyMap()
        }

    fun save(threadId: Long, body: String) {
        try {
            dao.insertOrUpdate(Draft(threadId = threadId, body = body, date = clock()))
        } catch (e: Exception) {
            onError(e)
        }
    }

    fun delete(threadId: Long) {
        try {
            dao.delete(threadId)
        } catch (e: Exception) {
            onError(e)
        }
    }

    /**
     * Keeps the composer's state as the thread's draft. Only plain text is kept: empty text, or
     * text with attachments, removes the draft.
     */
    fun store(threadId: Long, text: String, hasAttachments: Boolean) {
        if (text.isNotEmpty() && !hasAttachments) save(threadId, text) else delete(threadId)
    }

    companion object {
        /**
         * One thread for every draft read and write from the composer, so they run in the order they
         * were asked for: a read queued after a write sees that write.
         */
        private val ordered = Executors.newSingleThreadExecutor()

        /** Runs [work] after every draft read or write queued before it. */
        fun inOrder(work: () -> Unit) = ordered.execute(work)

        /**
         * The composer's text once [draft] is loaded into it. Text already there (shared in, restored
         * or dictated) is kept; a draft it does not already hold goes first, on its own line.
         */
        fun withDraft(composer: String, draft: String): String = when {
            draft.isEmpty() || containsWholeDraft(composer, draft) -> composer
            composer.isEmpty() -> draft
            else -> draft + "\n" + composer
        }

        private fun containsWholeDraft(composer: String, draft: String): Boolean {
            if (composer == draft) return true
            val start = draft.first()
            val end = draft.last()
            var index = composer.indexOf(draft)
            while (index >= 0) {
                val leftOk = index == 0 || !start.isLetterOrDigit() || !composer[index - 1].isLetterOrDigit()
                val after = index + draft.length
                val rightOk = after == composer.length || !end.isLetterOrDigit() || !composer[after].isLetterOrDigit()
                if (leftOk && rightOk) return true
                index = composer.indexOf(draft, index + 1)
            }
            return false
        }

        fun from(context: Context): DraftsRepository {
            val app = context.applicationContext
            return DraftsRepository(
                dao = app.getMessagesDB().DraftsDao(),
                onError = { e ->
                    e.printStackTrace()
                    app.showErrorToast(e)
                },
            )
        }
    }
}
