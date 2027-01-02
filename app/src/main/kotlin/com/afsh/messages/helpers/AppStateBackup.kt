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
        var folders = config.folders
        var foldersChanged = false
        backup.chats
            .filter { it.numbers.isNotEmpty() && (it.pinned || it.muted || it.archived || it.folders.isNotEmpty()) }
            .forEach { chat ->
            val threadId = context.getThreadId(chat.numbers.toSet())
            if (threadId == 0L) return@forEach
            if (chat.pinned) config.addPinnedConversationByThreadId(threadId)
            if (chat.muted) config.setConversationMuted(threadId, true)
            if (chat.archived) conversations.setArchived(threadId, true)
            chat.folders.forEach { name ->
                val updated = addToFolder(folders, name, threadId)
                if (updated !== folders) {
                    folders = updated
                    foldersChanged = true
                }
            }
        }
        if (foldersChanged) config.folders = folders
        backup.starred.forEach { star ->
            val where = "${Sms.ADDRESS} = ? AND ${Sms.DATE} = ?"
            context.queryCursor(Sms.CONTENT_URI, arrayOf(Sms._ID), where, arrayOf(star.address, star.date.toString())) {
                config.setMessageStarred(it.getLongValue(Sms._ID), isMMS = false, starred = true)
            }
        }
    }

    private fun addToFolder(folders: List<InboxFolder>, name: String, threadId: Long): List<InboxFolder> {
        val clean = name.trim()
        if (clean.isEmpty()) return folders
        val existing = folders.firstOrNull { it.name == clean }
        return when {
            existing == null -> folders.withNew(clean, setOf(threadId))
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

    /** Only the settings a backup keeps, each in the type and valid domain the app reads it as. */
    private fun restoreSettings(settings: Map<String, JsonElement>) {
        val editor = prefs.edit()
        settings.filterKeys { it in KEPT_SETTINGS }.forEach { (key, value) ->
            applySetting(editor, key, value)
        }
        editor.apply()
    }

    private fun applySetting(editor: android.content.SharedPreferences.Editor, key: String, value: JsonElement) {
        when {
            value is JsonArray -> {
                val items = value.mapNotNullTo(HashSet()) {
                    (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
                }
                editor.putStringSet(key, items)
            }
            value !is JsonPrimitive -> Unit
            value.isString -> if (isValidStringSetting(key, value.content)) editor.putString(key, value.content)
            value.booleanOrNull != null -> editor.putBoolean(key, value.booleanOrNull == true)
            key == MMS_FILE_SIZE_LIMIT ->
                value.longOrNull?.takeIf { it in VALID_MMS_LIMITS }?.let { editor.putLong(key, it) }
            else -> value.longOrNull?.let { number ->
                validatedIntSetting(key, number)?.let { editor.putInt(key, it) }
            }
        }
    }

    private fun isValidStringSetting(key: String, value: String): Boolean = when (key) {
        CALENDAR_SYSTEM -> CalendarSystem.entries.any { it.name == value }
        SPAM_PATTERNS -> {
            if (runCatching { org.json.JSONObject(value) }.isFailure) return false
            val patterns = SpamPatterns.fromJson(value)
            SpamPatternGroup.entries.all { group -> patterns[group].all { SpamPatterns.problem(it) == null } }
        }
        else -> true
    }

    private fun validatedIntSetting(key: String, value: Long): Int? = when (key) {
        LOCK_SCREEN_VISIBILITY -> value.toInt().takeIf { it in VALID_LOCK_VISIBILITIES }
        SWIPE_LEFT_ACTION, SWIPE_RIGHT_ACTION -> value.toInt().takeIf { id -> SwipeAction.entries.any { it.id == id } }
        UNDO_SEND_SECONDS -> value.toInt().takeIf { it in 0..MAX_UNDO_SEND_SECONDS }
        else -> null
    }

    private companion object {
        const val QUERY_LIMIT = 500
        const val MAX_UNDO_SEND_SECONDS = 60
        val VALID_LOCK_VISIBILITIES = setOf(LOCK_SCREEN_SENDER_MESSAGE, LOCK_SCREEN_SENDER, LOCK_SCREEN_NOTHING)
        val VALID_MMS_LIMITS = setOf(
            FILE_SIZE_NONE, FILE_SIZE_100_KB, FILE_SIZE_200_KB, FILE_SIZE_300_KB,
            FILE_SIZE_600_KB, FILE_SIZE_1_MB, FILE_SIZE_2_MB,
        )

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
