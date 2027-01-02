@file:Suppress("MagicNumber")
package com.afsh.messages.databases

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.afsh.messages.helpers.Converters
import com.afsh.messages.interfaces.AttachmentsDao
import com.afsh.messages.interfaces.ConversationsDao
import com.afsh.messages.interfaces.DraftsDao
import com.afsh.messages.interfaces.MessageAttachmentsDao
import com.afsh.messages.interfaces.MessagesDao
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.Draft
import com.afsh.messages.models.Message
import com.afsh.messages.models.MessageAttachment
import com.afsh.messages.models.RecycleBinMessage
import com.afsh.messages.models.SpamMessage

@Database(
    entities = [
        Conversation::class,
        Attachment::class,
        MessageAttachment::class,
        Message::class,
        RecycleBinMessage::class,
        Draft::class,
        SpamMessage::class
    ],
    version = 16
)
@TypeConverters(Converters::class)
abstract class MessagesDatabase : RoomDatabase() {

    abstract fun ConversationsDao(): ConversationsDao

    abstract fun AttachmentsDao(): AttachmentsDao

    abstract fun MessageAttachmentsDao(): MessageAttachmentsDao

    abstract fun MessagesDao(): MessagesDao

    abstract fun DraftsDao(): DraftsDao

    companion object {
        @Volatile
        private var db: MessagesDatabase? = null

        fun getInstance(context: Context): MessagesDatabase {
            if (db == null) {
                synchronized(MessagesDatabase::class) {
                    if (db == null) {
                        db = Room.databaseBuilder(
                            context = context.applicationContext,
                            klass = MessagesDatabase::class.java,
                            name = "conversations.db"
                        )
                            .addMigrations(MIGRATION_1_2)
                            .addMigrations(MIGRATION_2_3)
                            .addMigrations(MIGRATION_3_4)
                            .addMigrations(MIGRATION_4_5)
                            .addMigrations(MIGRATION_5_6)
                            .addMigrations(MIGRATION_6_7)
                            .addMigrations(MIGRATION_7_8)
                            .addMigrations(MIGRATION_8_9)
                            .addMigrations(MIGRATION_9_10)
                            .addMigrations(MIGRATION_10_11)
                            .addMigrations(MIGRATION_11_12)
                            .addMigrations(MIGRATION_12_13)
                            .addMigrations(MIGRATION_13_14)
                            .addMigrations(MIGRATION_14_15)
                            .addMigrations(MIGRATION_15_16)
                            .build()
                    }
                }
            }
            return db!!
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE IF NOT EXISTS `messages` (`id` INTEGER PRIMARY KEY NOT NULL, `body` TEXT NOT NULL, `type` INTEGER NOT NULL, `participants` TEXT NOT NULL, `date` INTEGER NOT NULL, `read` INTEGER NOT NULL, `thread_id` INTEGER NOT NULL, `is_mms` INTEGER NOT NULL, `attachment` TEXT, `sender_name` TEXT NOT NULL, `sender_photo_uri` TEXT NOT NULL, `subscription_id` INTEGER NOT NULL)")

                    execSQL("CREATE TABLE IF NOT EXISTS `message_attachments` (`id` INTEGER PRIMARY KEY NOT NULL, `text` TEXT NOT NULL, `attachments` TEXT NOT NULL)")

                    execSQL("CREATE TABLE IF NOT EXISTS `attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT, `message_id` INTEGER NOT NULL, `uri_string` TEXT NOT NULL, `mimetype` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `filename` TEXT NOT NULL)")
                    execSQL("CREATE UNIQUE INDEX `index_attachments_message_id` ON `attachments` (`message_id`)")
                }
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE conversations_new (`thread_id` INTEGER NOT NULL PRIMARY KEY, `snippet` TEXT NOT NULL, `date` INTEGER NOT NULL, `read` INTEGER NOT NULL, `title` TEXT NOT NULL, `photo_uri` TEXT NOT NULL, `is_group_conversation` INTEGER NOT NULL, `phone_number` TEXT NOT NULL)")

                    execSQL(
                        "INSERT OR IGNORE INTO conversations_new (thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number) " +
                                "SELECT thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number FROM conversations"
                    )

                    execSQL("DROP TABLE conversations")

                    execSQL("ALTER TABLE conversations_new RENAME TO conversations")

                    execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_conversations_thread_id` " +
                            "ON `conversations` (`thread_id`)"
                    )
                }
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE messages ADD COLUMN status INTEGER NOT NULL DEFAULT -1")
                }
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE messages ADD COLUMN is_scheduled INTEGER NOT NULL DEFAULT 0")
                    execSQL("ALTER TABLE conversations ADD COLUMN is_scheduled INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE conversations ADD COLUMN uses_custom_title INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE messages ADD COLUMN sender_phone_number TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE conversations ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                    execSQL("CREATE TABLE IF NOT EXISTS `recycle_bin_messages` (`id` INTEGER NOT NULL PRIMARY KEY, `deleted_ts` INTEGER NOT NULL)")
                    execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recycle_bin_messages_id` ON `recycle_bin_messages` (`id`)")
                }
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE IF NOT EXISTS `drafts` (`thread_id` INTEGER NOT NULL PRIMARY KEY, `body` TEXT NOT NULL, `date` INTEGER NOT NULL)")
                }
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE conversations ADD COLUMN unread_count INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_thread_id_date` ON `messages` (`thread_id`, `date`)")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE IF NOT EXISTS `spam_messages` (`id` INTEGER NOT NULL, `thread_id` INTEGER NOT NULL, `reason` INTEGER NOT NULL, `marked_ts` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    execSQL("CREATE INDEX IF NOT EXISTS `index_spam_messages_thread_id` ON `spam_messages` (`thread_id`)")
                    execSQL("ALTER TABLE conversations ADD COLUMN message_count INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        // BlockedMessage is no longer an entity. Its table stays until SpamBackfill has moved every row onto a
        // Telephony SMS and dropped it; Room ignores tables that belong to no entity.
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE IF NOT EXISTS `blocked_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `address` TEXT NOT NULL, `body` TEXT NOT NULL, `date` INTEGER NOT NULL, `reason` INTEGER NOT NULL)")
                }
            }
        }

        /**
         * Denormalizes the inbox preview onto conversations so the list query no longer runs
         * correlated subqueries over messages / spam_messages per row.
         */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN preview_snippet TEXT")
                db.execSQL("ALTER TABLE conversations ADD COLUMN preview_date INTEGER")
                db.execSQL("ALTER TABLE conversations ADD COLUMN all_spam INTEGER NOT NULL DEFAULT 0")
                // One-time backfill; the inbox list never runs these correlated subqueries again.
                db.execSQL(
                    """
                    UPDATE conversations SET
                    preview_snippet = (SELECT body FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id WHERE recycle_bin_messages.id IS NULL AND messages.thread_id = conversations.thread_id AND NOT (messages.is_mms = 0 AND messages.id IN (SELECT id FROM spam_messages)) ORDER BY messages.date DESC LIMIT 1),
                    preview_date = CASE WHEN (SELECT COUNT(*) FROM spam_messages WHERE spam_messages.thread_id = conversations.thread_id) > 0 THEN (SELECT date FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id WHERE recycle_bin_messages.id IS NULL AND messages.thread_id = conversations.thread_id AND NOT (messages.is_mms = 0 AND messages.id IN (SELECT id FROM spam_messages)) ORDER BY messages.date DESC LIMIT 1) END,
                    all_spam = CASE WHEN message_count > 0 AND (SELECT COUNT(*) FROM spam_messages WHERE spam_messages.thread_id = conversations.thread_id) >= message_count THEN 1 ELSE 0 END
                    """.trimIndent()
                )
            }
        }

        /**
         * SMS and MMS ids are separate Telephony sequences that overlap, so a cached message and a
         * recycle-bin entry are keyed by id and transport. Every row is kept. Ids were unique until now,
         * so a bin entry takes the transport of the cached message with its id; one with no cached
         * message stays an SMS entry.
         */
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `recycle_bin_messages_new` (`id` INTEGER NOT NULL, `is_mms` INTEGER NOT NULL, `deleted_ts` INTEGER NOT NULL, PRIMARY KEY(`id`, `is_mms`))")
                db.execSQL("INSERT INTO `recycle_bin_messages_new` (`id`, `is_mms`, `deleted_ts`) SELECT `recycle_bin_messages`.`id`, COALESCE(`messages`.`is_mms`, 0), `recycle_bin_messages`.`deleted_ts` FROM `recycle_bin_messages` LEFT OUTER JOIN `messages` ON `messages`.`id` = `recycle_bin_messages`.`id`")
                db.execSQL("DROP TABLE `recycle_bin_messages`")
                db.execSQL("ALTER TABLE `recycle_bin_messages_new` RENAME TO `recycle_bin_messages`")
                db.execSQL("CREATE TABLE IF NOT EXISTS `messages_new` (`id` INTEGER NOT NULL, `body` TEXT NOT NULL, `type` INTEGER NOT NULL, `status` INTEGER NOT NULL, `participants` TEXT NOT NULL, `date` INTEGER NOT NULL, `read` INTEGER NOT NULL, `thread_id` INTEGER NOT NULL, `is_mms` INTEGER NOT NULL, `attachment` TEXT, `sender_phone_number` TEXT NOT NULL, `sender_name` TEXT NOT NULL, `sender_photo_uri` TEXT NOT NULL, `subscription_id` INTEGER NOT NULL, `is_scheduled` INTEGER NOT NULL, PRIMARY KEY(`id`, `is_mms`))")
                db.execSQL("INSERT INTO `messages_new` (`id`, `body`, `type`, `status`, `participants`, `date`, `read`, `thread_id`, `is_mms`, `attachment`, `sender_phone_number`, `sender_name`, `sender_photo_uri`, `subscription_id`, `is_scheduled`) SELECT `id`, `body`, `type`, `status`, `participants`, `date`, `read`, `thread_id`, `is_mms`, `attachment`, `sender_phone_number`, `sender_name`, `sender_photo_uri`, `subscription_id`, `is_scheduled` FROM `messages`")
                db.execSQL("DROP TABLE `messages`")
                db.execSQL("ALTER TABLE `messages_new` RENAME TO `messages`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_thread_id_date` ON `messages` (`thread_id`, `date`)")
            }
        }
    }
}
