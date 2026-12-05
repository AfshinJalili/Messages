package com.afsh.messages

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.BLOCK_REASON_KEYWORD
import com.afsh.messages.models.SpamMessage
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every exported Room schema (app/schemas) opens at the latest version through the app's own migrations, with its
 * rows kept. One check per version, named migrationFrom<version>: MigrationCoverageTest fails a build that exports
 * a schema without one. Each database is a throwaway file.
 */
@RunWith(AndroidJUnit4::class)
class MigrationChecks {
    private val messageColumns =
        "id, body, type, participants, date, read, thread_id, is_mms, sender_phone_number, sender_name, sender_photo_uri, subscription_id, status, is_scheduled"

    private fun SupportSQLiteDatabase.columns(table: String): Set<String> = query("PRAGMA table_info($table)").use { cursor ->
        buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
    }

    private fun SupportSQLiteDatabase.legacySpamBodies(): List<String> = query("SELECT body FROM blocked_messages").use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }

    @Test
    fun migrationFrom10() = migratedToLatest(
        name = "migration-from-10-check.db",
        version = 10,
        seed = { db ->
            db.execSQL(
                "INSERT INTO conversations (thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number, is_scheduled, uses_custom_title, archived, unread_count) " +
                    "VALUES (5, 'oldest', 1, 0, 'Oldest', '', 0, '5550105', 0, 1, 0, 2)"
            )
            db.execSQL("INSERT INTO messages ($messageColumns) VALUES (50, 'kept body', 1, '[]', 4, 0, 5, 0, '', '', '', -1, -1, 0)")
            db.execSQL("INSERT INTO recycle_bin_messages (id, deleted_ts) VALUES (50, 9)")
            db.execSQL("INSERT INTO drafts (thread_id, body, date) VALUES (5, 'kept draft', 123)")
        },
    ) { room ->
        val row = room.ConversationsDao().getAll().single()
        check(row.threadId == 5L && row.title == "Oldest" && row.usesCustomTitle && row.unreadCount == 2 && !row.read) { "Row was $row" }
        check(row.messageCount == 0 && !row.allSpam) { "A new count starts unfilled and the thread visible: $row" }
        check(room.DraftsDao().getDraftById(5)?.body == "kept draft")
        val messages = room.MessagesDao()
        check(messages.getThreadMessagesFromRecycleBin(5).map { it.id to it.isMMS } == listOf(50L to false)) {
            "The binned SMS must stay in the bin"
        }
        val db = room.openHelper.writableDatabase
        check(db.legacySpamBodies().isEmpty()) { "Version 11 adds the legacy spam table, empty" }
    }

    @Test
    fun migrationFrom11() = migratedToLatest(
        name = "migration-from-11-check.db",
        version = 11,
        seed = { db ->
            db.execSQL("INSERT INTO drafts (thread_id, body, date) VALUES (1, 'keep draft', 123)")
            db.execSQL("INSERT INTO blocked_messages (address, body, date, reason) VALUES ('test', 'keep spam', 123, 1)")
        },
    ) { room ->
        val db = room.openHelper.writableDatabase
        check(room.DraftsDao().getDraftById(1)?.body == "keep draft")
        check(db.legacySpamBodies() == listOf("keep spam"))
        db.query("PRAGMA index_info(index_messages_thread_id_date)").use { cursor ->
            val columns = mutableListOf<String>()
            while (cursor.moveToNext()) columns.add(cursor.getString(2))
            check(columns == listOf("thread_id", "date"))
        }
        val columns = db.columns("conversations")
        check("preview_snippet" in columns && "preview_date" in columns && "all_spam" in columns)
    }

    @Test
    fun migrationFrom12() = migratedToLatest(
        name = "migration-from-12-check.db",
        version = 12,
        seed = { db ->
            db.execSQL(
                "INSERT INTO conversations (thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number, is_scheduled, uses_custom_title, archived, unread_count) " +
                    "VALUES (7, 'kept', 1, 1, 'Kept', '', 0, '5550100', 0, 0, 0, 0)"
            )
            db.execSQL("INSERT INTO blocked_messages (address, body, date, reason) VALUES ('5550100', 'legacy spam', 1, 1)")
        },
    ) { room ->
        check(room.openHelper.writableDatabase.legacySpamBodies() == listOf("legacy spam")) {
            "Legacy spam must survive until the backfill moves it"
        }
        val kept = room.ConversationsDao().getAll().single()
        check(kept.snippet == "kept" && kept.messageCount == 0)
        room.MessagesDao().insertSpamMarker(SpamMessage(id = 1, threadId = 7, reason = BLOCK_REASON_KEYWORD))
        check(room.ConversationsDao().getNonArchived().single().threadId == 7L) {
            "Migrated rows have no message count yet and must stay visible"
        }
    }

    @Test
    fun migrationFrom13() = migratedToLatest(
        name = "migration-from-13-check.db",
        version = 13,
        seed = { db ->
            db.execSQL(
                "INSERT INTO conversations (thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number, is_scheduled, uses_custom_title, archived, unread_count, message_count) " +
                    "VALUES (8, 'counted', 1, 1, 'Counted', '', 0, '5550108', 0, 0, 0, 0, 3)"
            )
            db.execSQL("INSERT INTO spam_messages (id, thread_id, reason, marked_ts) VALUES (80, 8, 1, 1)")
            db.execSQL("INSERT INTO blocked_messages (address, body, date, reason) VALUES ('5550108', 'still legacy', 1, 1)")
        },
    ) { room ->
        val row = room.ConversationsDao().getAll().single()
        check(row.threadId == 8L && row.messageCount == 3) { "Row was $row" }
        check(!row.allSpam) { "One marker among three messages leaves the thread visible" }
        check(room.MessagesDao().getSpamIds() == listOf(80L)) { "Spam markers must be kept" }
        check(room.openHelper.writableDatabase.legacySpamBodies() == listOf("still legacy")) {
            "Version 14 leaves the legacy table for the backfill"
        }
    }

    @Test
    fun migrationFrom14() = migratedToLatest(
        name = "migration-from-14-check.db",
        version = 14,
        seed = { db ->
            db.execSQL(
                "INSERT INTO conversations (thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number, is_scheduled, uses_custom_title, archived, unread_count, message_count) " +
                    "VALUES (3, 'provider', 1, 1, 'Preview', '', 0, '5550200', 0, 0, 0, 0, 2)"
            )
            db.execSQL("INSERT INTO messages ($messageColumns) VALUES (10, 'visible-body', 1, '[]', 5, 1, 3, 0, '', '', '', -1, -1, 0)")
            db.execSQL("INSERT INTO messages ($messageColumns) VALUES (11, 'spam-body', 1, '[]', 9, 1, 3, 0, '', '', '', -1, -1, 0)")
            db.execSQL("INSERT INTO spam_messages (id, thread_id, reason, marked_ts) VALUES (11, 3, 1, 1)")
        },
    ) { room ->
        val row = room.ConversationsDao().getNonArchived().single()
        check(row.threadId == 3L)
        check(row.snippet == "visible-body") { "Migration must backfill the visible preview as the inbox snippet" }
        check(row.date == 5) { "Spam threads must take their date from the latest visible message" }
        check(!row.allSpam)
    }

    /** SMS and MMS ids overlap: from v16 the cache and the recycle bin key on id and transport, keeping every v15 row. */
    @Test
    fun migrationFrom15() = migratedToLatest(
        name = "migration-from-15-check.db",
        version = 15,
        seed = { db ->
            db.execSQL("INSERT INTO messages ($messageColumns) VALUES (42, 'binned sms', 1, '[]', 5, 1, 3, 0, '', '', '', -1, -1, 0)")
            db.execSQL("INSERT INTO messages ($messageColumns) VALUES (43, 'binned mms', 1, '[]', 6, 1, 3, 1, '', '', '', -1, -1, 0)")
            db.execSQL("INSERT INTO messages ($messageColumns) VALUES (44, 'kept sms', 1, '[]', 7, 1, 3, 0, '', '', '', -1, -1, 0)")
            db.execSQL("INSERT INTO recycle_bin_messages (id, deleted_ts) VALUES (42, 8)")
            db.execSQL("INSERT INTO recycle_bin_messages (id, deleted_ts) VALUES (43, 9)")
        },
    ) { room ->
        val messages = room.MessagesDao()
        fun binned(threadId: Long) = messages.getThreadMessagesFromRecycleBin(threadId).map { it.id to it.isMMS }.toSet()
        check(binned(3) == setOf(42L to false, 43L to true)) { "Each bin entry keeps the transport of the message it named" }
        check(messages.getNonRecycledThreadMessages(3).map { it.body } == listOf("kept sms"))

        messages.insertOrUpdate(fixtureMessage(42, "mms in another thread", threadId = 4, isMms = true))
        check(binned(3) == setOf(42L to false, 43L to true)) { "Caching MMS 42 must not replace the binned SMS 42" }
        check(messages.getNonRecycledThreadMessages(4).map { it.id to it.isMMS } == listOf(42L to true)) {
            "MMS 42 must not inherit the bin entry of SMS 42"
        }
        check(messages.getRecycleBinSummaries().map { it.threadId to it.messageCount } == listOf(3L to 2))
    }
}
