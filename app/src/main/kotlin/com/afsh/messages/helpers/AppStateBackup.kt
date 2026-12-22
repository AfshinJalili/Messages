package com.afsh.messages.helpers

import android.content.Context
import android.provider.Telephony.Sms
import com.afsh.commons.extensions.getLongValue
import com.afsh.commons.extensions.getSharedPrefs
import com.afsh.commons.extensions.getStringValue
import com.afsh.commons.extensions.queryCursor
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.getAddresses
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.extensions.getThreadParticipants
import com.afsh.messages.models.AppBackup
import com.afsh.messages.models.ChatBackup
import com.afsh.messages.models.StarredBackup
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Puts stars, pins, mutes, archives, folders and settings into a backup, and back. Blocking.
 *
 * Starred MMS are left out: an MMS gets a new time when it is restored, so nothing would find it again. The app
 * lock and the locked chats stay out too, since a backup file can be read by anyone who has it.
 */
class AppStateBackup(private val context: Context) {
    private val config = context.config
    private val prefs = context.getSharedPrefs()

    fun capture(): AppBackup {
        val folders = config.folders
        val pinned = config.pinnedConversations
        val chats = context.conversationsDB
            .getAll()
            .filterNot { it.isScheduled || ChatLock.from(context).isLocked(it.threadId) }
            .mapNotNull { chat ->
                val inFolders = folders.filter { chat.threadId in it.threads }.map { it.name }
                val isPinned = chat.threadId.toString() in pinned
                // A mute that ends by itself would be over by the time it is restored.
                val muted = config.isConversationMuted(chat.threadId) && config.mutedUntil(chat.threadId) == null
                ChatBackup(emptyList(), isPinned, muted, chat.isArchived, inFolders)
                    .takeIf { it != ChatBackup(emptyList()) }
                    ?.copy(numbers = context.getThreadParticipants(chat.threadId, null).getAddresses())
            }
        return AppBackup(
            chats,
            starredTexts(),
            KEPT_SETTINGS.mapNotNull { key -> prefs.all[key]?.toJson()?.let { key to it } }.toMap(),
        )
    }

    fun restore(backup: AppBackup) {
        // Settings first: folders restored below join the ones there.
        restoreSettings(backup.settings)
        val conversations = ConversationRepository.from(context)
        backup.chats.filter { it.numbers.isNotEmpty() }.forEach { chat ->
            val threadId = context.getThreadId(chat.numbers.toSet())
            if (chat.pinned) config.addPinnedConversationByThreadId(threadId)
            if (chat.muted) config.setConversationMuted(threadId, true)
            if (chat.archived) conversations.setArchived(threadId, true)
            chat.folders.forEach { name -> addToFolder(name, threadId) }
        }
        backup.starred.forEach { star ->
            val where = "${Sms.ADDRESS} = ? AND ${Sms.DATE} = ?"
            context.queryCursor(Sms.CONTENT_URI, arrayOf(Sms._ID), where, arrayOf(star.address, star.date.toString())) {
                config.setMessageStarred(it.getLongValue(Sms._ID), isMMS = false, starred = true)
            }
        }
    }

    private fun addToFolder(name: String, threadId: Long) {
        val folders = config.folders
        val existing = folders.firstOrNull { it.name == name }
        config.folders = when {
            existing == null -> folders.withNew(name, setOf(threadId))
            threadId in existing.threads -> folders
            else -> folders.toggled(existing.id, setOf(threadId))
        }
    }

    private fun starredTexts(): List<StarredBackup> {
        val starred = ArrayList<StarredBackup>()
        config.starredMessages.mapNotNull { it.toLongOrNull() }.chunked(QUERY_LIMIT).forEach { ids ->
            val where = "${Sms._ID} IN (${ids.joinToString(",")})"
            context.queryCursor(Sms.CONTENT_URI, arrayOf(Sms.ADDRESS, Sms.DATE), where) {
                starred += StarredBackup(it.getStringValue(Sms.ADDRESS).orEmpty(), it.getLongValue(Sms.DATE))
            }
        }
        return starred
    }

    private fun Any.toJson(): JsonElement? = when (this) {
        is Boolean -> JsonPrimitive(this)
        is Number -> JsonPrimitive(this)
        is String -> JsonPrimitive(this)
        is Set<*> -> JsonArray(map { JsonPrimitive(it.toString()) })
        else -> null
    }

    /** Only the settings a backup keeps, each in the type the app reads it as. */
    private fun restoreSettings(settings: Map<String, JsonElement>) {
        val editor = prefs.edit()
        settings.filterKeys { it in KEPT_SETTINGS }.forEach { (key, value) ->
            when {
                value is JsonArray -> editor.putStringSet(key, value.mapTo(HashSet()) { (it as JsonPrimitive).content })
                value !is JsonPrimitive -> Unit
                value.isString -> editor.putString(key, value.content)
                value.booleanOrNull != null -> editor.putBoolean(key, value.content.toBoolean())
                key == MMS_FILE_SIZE_LIMIT -> value.longOrNull?.let { editor.putLong(key, it) }
                else -> value.longOrNull?.let { editor.putInt(key, it.toInt()) }
            }
        }
        editor.apply()
    }

    private companion object {
        const val QUERY_LIMIT = 500

        val KEPT_SETTINGS = setOf(
            SHOW_CHARACTER_COUNTER, SHOW_INBOX_UNREAD_COUNT, SEND_ON_ENTER, USE_SIMPLE_CHARACTERS,
            ENABLE_DELIVERY_REPORTS,
            SEND_LONG_MESSAGE_MMS, SEND_GROUP_MESSAGE_MMS, LOCK_SCREEN_VISIBILITY, MMS_FILE_SIZE_LIMIT, USE_RECYCLE_BIN,
            CALENDAR_SYSTEM, SWIPE_LEFT_ACTION, SWIPE_RIGHT_ACTION, RULE_FILTER_ENABLED, SPAM_PATTERNS,
            BLOCKED_KEYWORDS_ORDERED,
            ALLOWED_NUMBERS, SPAM_NUMBERS, DEFAULT_NUMBERS, DELETE_OLD_CODES, UNDO_SEND_SECONDS, QUICK_REPLIES,
        )
    }
}
