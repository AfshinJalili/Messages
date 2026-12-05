package com.afsh.messages

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.databases.MessagesDatabase
import com.afsh.messages.helpers.ConversationEffects
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.TelephonyConversations
import com.afsh.messages.models.Conversation
import org.json.JSONObject

private const val SCHEMAS = "com.afsh.messages.databases.MessagesDatabase"

/** The newest exported Room schema version: the version [MessagesDatabase] is at. */
fun latestSchemaVersion(): Int =
    checkNotNull(InstrumentationRegistry.getInstrumentation().context.assets.list(SCHEMAS)) { "No exported schemas" }
        .mapNotNull { it.removeSuffix(".json").toIntOrNull() }
        .max()

/**
 * [migratedDatabase] through every step from [version] to [latestSchemaVersion], as an install at [version]
 * meets them. A missing step fails the open.
 */
fun <T> migratedToLatest(
    name: String,
    version: Int,
    seed: (SQLiteDatabase) -> Unit,
    block: (MessagesDatabase) -> T,
): T = migratedDatabase(
    name = name,
    version = version,
    migrations = (version until latestSchemaVersion()).map { "MIGRATION_${it}_${it + 1}" },
    seed = seed,
    block = block,
)

/**
 * A throwaway database file built from the exported Room schema of [version], seeded by [seed],
 * then opened through [migrations] (field names on [MessagesDatabase]). Opening validates the
 * result against the current entities. The file is deleted afterwards.
 */
fun <T> migratedDatabase(
    name: String,
    version: Int,
    migrations: List<String>,
    seed: (SQLiteDatabase) -> Unit,
    block: (MessagesDatabase) -> T,
): T {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    context.deleteDatabase(name)
    return try {
        val schema = instrumentation.context.assets.open("$SCHEMAS/$version.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            seed(db)
            db.version = version
        }
        val steps = migrations.map {
            MessagesDatabase::class.java.getDeclaredField(it).apply { isAccessible = true }.get(null) as Migration
        }
        val room = Room.databaseBuilder(context, MessagesDatabase::class.java, name).addMigrations(*steps.toTypedArray()).build()
        try {
            room.openHelper.writableDatabase
            block(room)
        } finally {
            room.close()
        }
    } finally {
        context.deleteDatabase(name)
    }
}

/**
 * Runs [block] on an empty in-memory database. Fixtures stay there: the app's database, which a reconcile from a
 * neighbouring check can rewrite, is never touched.
 */
fun withInMemoryDatabase(block: (MessagesDatabase) -> Unit) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java).allowMainThreadQueries().build()
    return try {
        block(database)
    } finally {
        database.close()
    }
}

/**
 * The conversation owner over [database] and the device's real Telephony provider. Previews refresh in [database];
 * events, shortcuts and notification channels go nowhere; a sender is named by its address.
 */
fun conversationRepository(database: MessagesDatabase): ConversationRepository {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    lateinit var repository: ConversationRepository
    val effects = object : ConversationEffects {
        override fun refreshPreview(threadIds: Collection<Long>) = threadIds.distinct().forEach(repository::refreshPreview)
        override fun publish(event: MessagingEvent) = Unit
        override fun setManuallyUnread(threadId: Long, messageId: Long, isMms: Boolean) = Unit
        override fun clearManuallyUnread(threadId: Long) = Unit
        override fun forgetThread(threadId: Long) = Unit
        override fun updateShortcut(conversation: Conversation) = Unit
        override fun sender(address: String) = address to ""
        override fun photoUri(address: String) = ""
        override fun onError(e: Exception) = throw e
        override fun runInTransaction(block: () -> Unit) = database.runInTransaction(block)
    }
    repository = ConversationRepository(
        conversations = database.ConversationsDao(),
        messages = database.MessagesDao(),
        drafts = database.DraftsDao(),
        telephony = TelephonyConversations(context),
        effects = effects,
    )
    return repository
}
