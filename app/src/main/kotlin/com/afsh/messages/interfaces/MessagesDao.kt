@file:Suppress("MaxLineLength")
package com.afsh.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.afsh.messages.helpers.MessageRef
import com.afsh.messages.models.CachedSearchText
import com.afsh.messages.models.Message
import com.afsh.messages.models.MessagePreview
import com.afsh.messages.models.RecycleBinMessage
import com.afsh.messages.models.RecycleBinSummary
import com.afsh.messages.models.SpamMessage

/**
 * Joins each cached message to its recycle-bin entry, if it has one. SMS and MMS ids overlap, so the
 * entry must match on transport as well as id.
 */
internal const val JOIN_RECYCLE_BIN =
    "LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms"

@Dao
interface MessagesDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertOrUpdate(message: Message)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertRecycleBinEntry(recycleBinMessage: RecycleBinMessage)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertRecycleBinEntries(entries: List<RecycleBinMessage>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertSpamMarker(spamMessage: SpamMessage)

    @Query("DELETE FROM spam_messages WHERE id = :id")
    fun deleteSpamMarker(id: Long)

    @Query("DELETE FROM spam_messages WHERE thread_id = :threadId")
    fun deleteThreadSpamMarkers(threadId: Long)

    @Query("SELECT id FROM spam_messages")
    fun getSpamIds(): List<Long>

    @Query("SELECT * FROM spam_messages")
    fun getSpamMarkers(): List<SpamMessage>

    @Query("SELECT id FROM spam_messages WHERE thread_id = :threadId")
    fun getThreadSpamIds(threadId: Long): List<Long>

    @Query("SELECT * FROM spam_messages WHERE thread_id = :threadId")
    fun getThreadSpamMarkers(threadId: Long): List<SpamMessage>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertOrIgnore(message: Message): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertMessages(messages: List<Message>)

    @Query("SELECT * FROM messages")
    fun getAll(): List<Message>

    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NOT NULL")
    fun getAllRecycleBinMessages(): List<Message>

    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NULL AND is_scheduled = 1")
    fun getAllScheduledMessages(): List<Message>

    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NOT NULL AND recycle_bin_messages.deleted_ts < :timestamp")
    fun getOldRecycleBinMessages(timestamp: Long): List<Message>

    @Query("SELECT * FROM messages WHERE thread_id = :threadId")
    fun getThreadMessages(threadId: Long): List<Message>

    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NULL AND thread_id = :threadId")
    fun getNonRecycledThreadMessages(threadId: Long): List<Message>

    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NOT NULL AND thread_id = :threadId")
    fun getThreadMessagesFromRecycleBin(threadId: Long): List<Message>

    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NULL AND thread_id = :threadId AND is_scheduled = 1")
    fun getScheduledThreadMessages(threadId: Long): List<Message>

    /** Scheduled message [id], whatever thread it is in now; null when it was sent or deleted. */
    @Query("SELECT * FROM messages WHERE id = :id AND is_scheduled = 1 LIMIT 1")
    fun getScheduledMessage(id: Long): Message?

    /** One row per conversation in the recycle bin: how many of its messages it holds and the latest deletion. */
    @Query("SELECT messages.thread_id AS thread_id, COUNT(*) AS message_count, MAX(recycle_bin_messages.deleted_ts) AS deleted_ts FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NOT NULL GROUP BY messages.thread_id")
    fun getRecycleBinSummaries(): List<RecycleBinSummary>

    @Query("SELECT COUNT(*) FROM recycle_bin_messages")
    fun getArchivedCount(): Int

    @Query("SELECT COUNT(*) FROM spam_messages WHERE thread_id = :threadId")
    fun getThreadSpamCount(threadId: Long): Int

    /** How many messages of [threadId] are in the recycle bin, spam left out: [getThreadSpamCount] has it. */
    @Query(
        """SELECT COUNT(*) FROM messages $JOIN_RECYCLE_BIN
        WHERE recycle_bin_messages.id IS NOT NULL AND messages.thread_id = :threadId
        AND NOT (messages.is_mms = 0 AND messages.id IN (SELECT id FROM spam_messages))"""
    )
    fun getThreadRecycledCount(threadId: Long): Int

    @Query("SELECT thread_id FROM messages WHERE id = :id AND is_mms = :isMms")
    fun getThreadIdForMessage(id: Long, isMms: Boolean): Long?

    @Query(
        """SELECT messages.body AS body, messages.date AS date FROM messages
        $JOIN_RECYCLE_BIN
        WHERE recycle_bin_messages.id IS NULL
        AND messages.thread_id = :threadId
        AND messages.is_scheduled = 0
        AND NOT (messages.is_mms = 0 AND messages.id IN (SELECT id FROM spam_messages))
        ORDER BY messages.date DESC LIMIT 1"""
    )
    fun getLatestVisiblePreview(threadId: Long): MessagePreview?

    /**
     * The date of [threadId]'s newest cached Telephony message, spam and recycled included; null when
     * none. Scheduled messages are left out: Telephony does not have them yet.
     */
    @Query("SELECT MAX(date) FROM messages WHERE thread_id = :threadId AND is_scheduled = 0")
    fun getThreadLatestDate(threadId: Long): Int?

    /**
     * True when [threadId] has a Telephony message at [date] that a thread [snippet] can name: an SMS
     * whose body starts with it (providers may truncate the snippet, or turn a line break into a
     * space, so whitespace is ignored), or any MMS, whose snippet is a subject or text part that need
     * not match the cached body.
     */
    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE thread_id = :threadId AND is_scheduled = 0 AND date = :date AND (is_mms = 1 OR instr(replace(replace(replace(replace(body, ' ', ''), char(10), ''), char(13), ''), char(9), ''), replace(replace(replace(replace(:snippet, ' ', ''), char(10), ''), char(13), ''), char(9), '')) = 1))")
    fun hasMessageForSnippet(threadId: Long, date: Int, snippet: String): Boolean

    @Query("""SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NULL AND body LIKE :pattern ESCAPE '\'""")
    fun getMessagesLike(pattern: String): List<Message>

    /** Messages containing [text] literally, `%` and `_` included; only ASCII case is ignored. */
    fun getMessagesWithText(text: String): List<Message> =
        getMessagesLike("%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%")

    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NULL AND messages.id IN (:ids)")
    fun getMessagesWithIds(ids: List<Long>): List<Message>

    /** Every message the inbox's search may show: spam and recycled ones are left out. */
    @Query(
        """SELECT messages.id AS id, messages.is_mms AS isMms, messages.date AS date FROM messages
        $JOIN_RECYCLE_BIN
        WHERE recycle_bin_messages.id IS NULL
        AND NOT (messages.is_mms = 0 AND messages.id IN (SELECT id FROM spam_messages))"""
    )
    fun getSearchableRefs(): List<MessageRef>

    /** Every message a search inside [threadId] may show: its spam too, which the conversation shows. */
    /**
     * The newest received SMS with a word bank transactions use, in Persian or Arabic letters; the caller reads which
     * of them are one.
     */
    @Query("SELECT messages.* FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NULL AND type = 1 AND messages.is_mms = 0 AND (body LIKE '%مانده%' OR body LIKE '%موجود%' OR body LIKE '%حساب%' OR body LIKE '%سپرده%' OR body LIKE '%کارت%' OR body LIKE '%كارت%') ORDER BY date DESC LIMIT :limit")
    fun getBankTexts(limit: Int): List<Message>

    /** Received SMS from before [before] (seconds) that are neither recycled nor spam. */
    @Query(
        """SELECT messages.* FROM messages $JOIN_RECYCLE_BIN
        WHERE recycle_bin_messages.id IS NULL AND type = 1 AND messages.is_mms = 0 AND is_scheduled = 0
        AND date < :before
        AND NOT (messages.is_mms = 0 AND messages.id IN (SELECT id FROM spam_messages))"""
    )
    fun getReceivedTextsBefore(before: Int): List<Message>

    /** Keyset-paged received SMS from before [before] (seconds), excluding recycle bin and spam. */
    @Query(
        """SELECT messages.* FROM messages $JOIN_RECYCLE_BIN
        WHERE recycle_bin_messages.id IS NULL AND type = 1 AND messages.is_mms = 0 AND is_scheduled = 0
        AND date < :before
        AND NOT (messages.is_mms = 0 AND messages.id IN (SELECT id FROM spam_messages))
        AND (date < :cursorDate OR (date = :cursorDate AND messages.id < :cursorId))
        ORDER BY date DESC, messages.id DESC
        LIMIT :limit"""
    )
    fun getReceivedTextsBeforePage(before: Int, cursorDate: Int, cursorId: Long, limit: Int): List<Message>

    @Query("SELECT messages.id AS id, messages.is_mms AS isMms, messages.date AS date FROM messages $JOIN_RECYCLE_BIN WHERE recycle_bin_messages.id IS NULL AND thread_id = :threadId")
    fun getThreadRefs(threadId: Long): List<MessageRef>

    @Query("SELECT id, is_mms AS isMms, 0 AS date FROM recycle_bin_messages")
    fun getRecycledRefs(): List<MessageRef>

    @Query("SELECT id, body, attachment FROM messages WHERE is_mms = :isMms AND id IN (:ids)")
    fun getSearchTexts(ids: List<Long>, isMms: Boolean): List<CachedSearchText>

    @Query("UPDATE messages SET read = 1 WHERE id = :id AND is_mms = :isMMS")
    fun markRead(id: Long, isMMS: Boolean)

    @Query("UPDATE messages SET read = 0 WHERE id = :id AND is_mms = :isMMS")
    fun markUnread(id: Long, isMMS: Boolean)

    @Query("UPDATE messages SET read = 1 WHERE thread_id = :threadId AND NOT (is_mms = 0 AND id IN (SELECT id FROM spam_messages))")
    fun markThreadRead(threadId: Long)

    @Query("UPDATE messages SET type = :type WHERE id = :id AND is_mms = :isMms")
    fun updateType(id: Long, isMms: Boolean, type: Int): Int

    @Query("UPDATE messages SET status = :status WHERE id = :id AND is_mms = :isMms")
    fun updateStatus(id: Long, isMms: Boolean, status: Int): Int

    @Transaction
    fun delete(id: Long, isMms: Boolean) {
        deleteFromMessages(id, isMms)
        deleteFromRecycleBin(id, isMms)
    }

    @Query("DELETE FROM messages WHERE id = :id AND is_mms = :isMms")
    fun deleteFromMessages(id: Long, isMms: Boolean)

    @Query("DELETE FROM recycle_bin_messages WHERE id = :id AND is_mms = :isMms")
    fun deleteFromRecycleBin(id: Long, isMms: Boolean)

    /** Sets the Telephony message type of scheduled message [id], such as failed (see Message.isFailedSchedule). */
    @Query("UPDATE messages SET type = :type WHERE id = :id AND is_scheduled = 1")
    fun setScheduledType(id: Long, type: Int)

    /** A scheduled message lives only in Room, under an id of its own (see generateRandomId), and is never binned. */
    @Query("DELETE FROM messages WHERE id = :id AND is_scheduled = 1")
    fun deleteScheduledMessage(id: Long)

    @Transaction
    fun deleteThreadMessages(threadId: Long) {
        deleteThreadMessagesFromRecycleBin(threadId)
        deleteThreadSpamMarkers(threadId)
        deleteAllThreadMessages(threadId)
    }

    @Query("DELETE FROM messages WHERE thread_id = :threadId")
    fun deleteAllThreadMessages(threadId: Long)

    @Query("DELETE FROM recycle_bin_messages WHERE EXISTS (SELECT 1 FROM messages WHERE messages.thread_id = :threadId AND messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms)")
    fun deleteThreadMessagesFromRecycleBin(threadId: Long)

    @Query("DELETE FROM messages")
    fun deleteAll()
}
