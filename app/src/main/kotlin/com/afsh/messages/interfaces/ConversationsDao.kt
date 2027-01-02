package com.afsh.messages.interfaces

import com.afsh.messages.models.ThreadSentCount
import com.afsh.messages.models.ThreadUnreadCount
import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.ConversationWithSnippetOverride

// Inbox and archive read denormalized preview_* / all_spam columns. Correlated per-row
// subqueries over messages belonged to an earlier schema and must not return here.
private const val PREVIEW_COLUMNS = "preview_snippet as new_snippet, preview_date as new_date, *"

@Dao
interface ConversationsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertOrUpdate(conversation: Conversation): Long

    @Query("SELECT $PREVIEW_COLUMNS FROM conversations WHERE archived = 0 AND all_spam = 0")
    fun getNonArchivedWithLatestSnippet(): List<ConversationWithSnippetOverride>

    fun getNonArchived(): List<Conversation> {
        return getNonArchivedWithLatestSnippet().map { it.toConversation() }
    }

    @Query("SELECT $PREVIEW_COLUMNS FROM conversations WHERE archived = 0 AND all_spam = 0")
    fun observeNonArchivedWithLatestSnippet(): LiveData<List<ConversationWithSnippetOverride>>

    @Query("SELECT $PREVIEW_COLUMNS FROM conversations WHERE archived = 1 AND all_spam = 0")
    fun getAllArchivedWithLatestSnippet(): List<ConversationWithSnippetOverride>

    fun getAllArchived(): List<Conversation> {
        return getAllArchivedWithLatestSnippet().map { it.toConversation() }
    }

    @Query("SELECT (SELECT body FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NOT NULL AND messages.thread_id = conversations.thread_id ORDER BY messages.date DESC LIMIT 1) as new_snippet, NULL as new_date, * FROM conversations WHERE (SELECT COUNT(*) FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NOT NULL AND messages.thread_id = conversations.thread_id) > 0")
    fun getAllWithMessagesInRecycleBinWithLatestSnippet(): List<ConversationWithSnippetOverride>

    fun getAllWithMessagesInRecycleBin(): List<Conversation> {
        return getAllWithMessagesInRecycleBinWithLatestSnippet().map { it.toConversation() }
    }

    @Query("SELECT * FROM conversations")
    fun getAll(): List<Conversation>

    /** Rows that stand for a Telephony thread: all but the temporary ones of scheduled messages, which only Room has. */
    @Query("SELECT COUNT(*) FROM conversations WHERE is_scheduled = 0")
    fun getTelephonyThreadCount(): Int

    @Query("SELECT * FROM conversations WHERE thread_id = :threadId")
    fun getConversationWithThreadId(threadId: Long): Conversation?

    /** Conversations people search may show, newest first: not spam, and not with every message recycled. */
    @Query(
        """SELECT $PREVIEW_COLUMNS FROM conversations WHERE all_spam = 0
        AND (NOT EXISTS (SELECT 1 FROM messages WHERE messages.thread_id = conversations.thread_id)
            OR EXISTS (SELECT 1 FROM messages $JOIN_RECYCLE_BIN
                WHERE recycle_bin_messages.id IS NULL AND messages.thread_id = conversations.thread_id))
        ORDER BY date DESC"""
    )
    fun getSearchablePeople(): List<ConversationWithSnippetOverride>

    /** Threads with a cached message from the user; type 2 is "sent" for SMS and MMS alike. */
    @Query("SELECT thread_id, COUNT(*) AS sent_count FROM messages WHERE type = 2 GROUP BY thread_id")
    fun getSentCounts(): List<ThreadSentCount>

    @Query("UPDATE conversations SET read = 1, unread_count = 0 WHERE thread_id = :threadId")
    fun markRead(threadId: Long)

    @Query("UPDATE conversations SET read = (:count = 0), unread_count = :count WHERE thread_id = :threadId")
    fun updateUnreadCount(threadId: Long, count: Int)

    /** Every visible inbox thread's stored unread count, without the inbox's per-row subqueries. */
    @Query("SELECT thread_id, unread_count FROM conversations WHERE archived = 0 AND all_spam = 0")
    fun getUnreadCounts(): List<ThreadUnreadCount>

    @Query("UPDATE conversations SET read = 0 WHERE thread_id = :threadId")
    fun markUnread(threadId: Long)

    @Query("UPDATE conversations SET archived = 1 WHERE thread_id = :threadId")
    fun moveToArchive(threadId: Long)

    @Query("UPDATE conversations SET archived = 0 WHERE thread_id = :threadId")
    fun unarchive(threadId: Long)

    @Query(
        "UPDATE conversations SET preview_snippet = :snippet, preview_date = :date, all_spam = :allSpam WHERE thread_id = :threadId"
    )
    fun updatePreview(threadId: Long, snippet: String?, date: Int?, allSpam: Boolean)

    @Query("DELETE FROM conversations WHERE thread_id = :threadId")
    fun deleteThreadId(threadId: Long)
}
