package com.afsh.messages.helpers

import android.content.Context
import android.util.Log
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.getMessagesDB
import kotlinx.coroutines.CancellationException

/**
 * Runs the Spam folder through today's patterns. One-time codes caught by a phrase or a rule, and
 * rule matches the patterns no longer block, go back to their conversations. Messages caught by a
 * blocked sender stay. Returns how many moved.
 */
object SpamRecheck {
    private const val TAG = "SpamRecheck"

    // Boundary: provider, Room, and regex errors must be logged before rethrowing.
    @Suppress("TooGenericExceptionCaught")
    fun run(context: Context): Int = try {
        val patterns = context.config.spamPatterns
        val released = ConversationRepository.from(context).spamMessages().filter { message ->
            when (message.reason) {
                BLOCK_REASON_KEYWORD -> isCode(patterns, message.body)
                BLOCK_REASON_RULE -> RuleBasedFilter.explain(patterns, message.body).verdict != FilterVerdict.BLOCK
                else -> false
            }
        }
        if (released.isEmpty()) {
            0
        } else {
            val database = context.getMessagesDB()
            val dao = database.MessagesDao()
            val threads = released.map { it.threadId }.distinct()
            database.runInTransaction {
                released.forEach { dao.deleteSpamMarker(it.id) }
                ConversationPreview.refresh(context, threads)
            }
            InboxRepository.refreshUnreadCounts(context, threads)
            InboxRepository.scheduleProviderReconcile(context, immediate = true)
            released.size
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Failed to recheck spam folder", e)
        throw e
    }

    private fun isCode(patterns: SpamPatterns, body: String) =
        RuleBasedFilter.explain(patterns, body).rule == FilterRule.ONE_TIME_CODE
}
