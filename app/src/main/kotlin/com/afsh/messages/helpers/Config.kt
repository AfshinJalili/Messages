package com.afsh.messages.helpers

import android.content.Context
import androidx.core.content.ContextCompat
import com.afsh.commons.extensions.canonicalNumber
import com.afsh.commons.extensions.isSameNumber
import com.afsh.commons.helpers.BACKGROUND_COLOR
import com.afsh.commons.helpers.BaseConfig
import com.afsh.commons.helpers.IS_SYSTEM_THEME_ENABLED
import com.afsh.commons.helpers.TEXT_COLOR
import com.afsh.messages.R
import com.afsh.messages.extensions.getDefaultKeyboardHeight
import com.afsh.messages.models.Conversation
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
class Config(context: Context) : BaseConfig(context) {
    companion object {
        private val BLOCKED_KEYWORD_LIST = ListSerializer(String.serializer())
        private val prefsLock = Any()

        @Volatile
        private var cachedPatterns: Pair<String?, SpamPatterns>? = null

        @Volatile
        private var cachedBlockedKeywords: Pair<String?, Set<String>>? = null

        fun newInstance(context: Context) = Config(context)
    }

    /**
     * Runs at every start. The first run defaults Appearance to System (follow device light/dark);
     * every run points Commons' stored accent at the theme's primary role, so nothing (app lock,
     * Commons widgets) keeps an older palette. Wallpaper / Material You never applies.
     */
    fun applyThemeDefaults() {
        if (!prefs.getBoolean(THEME_DEFAULTS_APPLIED, false)) {
            if (!prefs.contains(IS_SYSTEM_THEME_ENABLED)) {
                isSystemThemeEnabled = true
                if (!prefs.contains(BACKGROUND_COLOR)) {
                    backgroundColor = ContextCompat.getColor(context, com.afsh.commons.R.color.m3_surface)
                }
                if (!prefs.contains(TEXT_COLOR)) {
                    textColor = ContextCompat.getColor(context, com.afsh.commons.R.color.m3_on_surface)
                }
            }
            prefs.edit().putBoolean(THEME_DEFAULTS_APPLIED, true).apply()
        }
        if (!prefs.contains(APP_ICON)) appIcon = AppIcon.shown(context)
        syncAccentWithTheme()
    }

    /** The chosen launcher icon, which also picks the palette; [AppIcon.show] puts it on the home screen. */
    var appIcon: AppIcon
        get() = AppIcon.entries.firstOrNull { it.name == prefs.getString(APP_ICON, null) } ?: AppIcon.DEFAULT
        set(appIcon) = prefs.edit().putString(APP_ICON, appIcon.name).apply()

    /** Commons' accent follows the theme's primary role; call after the light or dark choice or the icon changes. */
    fun syncAccentWithTheme() {
        val primary = context.primaryRoleColor()
        if (primaryColor != primary) primaryColor = primary
        if (accentColor != primary) accentColor = primary
    }

    fun saveUseSIMIdAtNumber(number: String, SIMId: Int) {
        prefs.edit().putInt(USE_SIM_ID_PREFIX + number, SIMId).apply()
    }

    fun getUseSIMIdAtNumber(number: String) = prefs.getInt(USE_SIM_ID_PREFIX + number, 0)

    /** The number a new message to a contact with several goes to, one per contact at most. */
    private var defaultNumbers: Set<String>
        get() = prefs.getStringSet(DEFAULT_NUMBERS, emptySet())!!
        set(value) = prefs.edit().putStringSet(DEFAULT_NUMBERS, value).apply()

    /** The default among one contact's [numbers], or null to ask. */
    fun defaultNumber(numbers: List<String>): String? =
        defaultNumbers.let { chosen -> numbers.firstOrNull { chosen.containsNumber(it) } }

    /** Makes [number] the default among one contact's [numbers]; null asks every time again. */
    fun setDefaultNumber(numbers: List<String>, number: String?) {
        defaultNumbers = defaultNumbers.filterNot { numbers.containsNumber(it) }.toSet() + setOfNotNull(number)
    }

    /**
     * The calendar dates are written in, independent of the app language. Stored on the first run (see
     * [applyCalendarDefault]), so changing the language later never changes it.
     */
    var calendarSystem: CalendarSystem
        get() = CalendarSystem.entries.firstOrNull { it.name == prefs.getString(CALENDAR_SYSTEM, null) } ?: CalendarSystem.GREGORIAN
        set(calendarSystem) = prefs.edit().putString(CALENDAR_SYSTEM, calendarSystem.name).apply()

    /** Runs at every start; only the first run, with nothing stored yet, picks the calendar from [deviceLanguage]. */
    fun applyCalendarDefault(deviceLanguage: String) {
        if (!prefs.contains(CALENDAR_SYSTEM)) calendarSystem = defaultCalendarSystem(deviceLanguage)
    }

    /** On by default: Persian text fills an SMS at 70 characters, and each further part costs another SMS. */
    var showCharacterCounter: Boolean
        get() = prefs.getBoolean(SHOW_CHARACTER_COUNTER, false)
        set(showCharacterCounter) = prefs.edit()
            .putBoolean(SHOW_CHARACTER_COUNTER, showCharacterCounter).apply()

    /** Unread message count on the Inbox navigation item; off by default. */
    var showInboxUnreadCount: Boolean
        get() = prefs.getBoolean(SHOW_INBOX_UNREAD_COUNT, false)
        set(showInboxUnreadCount) = prefs.edit()
            .putBoolean(SHOW_INBOX_UNREAD_COUNT, showInboxUnreadCount).apply()

    var useSimpleCharacters: Boolean
        get() = prefs.getBoolean(USE_SIMPLE_CHARACTERS, false)
        set(useSimpleCharacters) = prefs.edit()
            .putBoolean(USE_SIMPLE_CHARACTERS, useSimpleCharacters).apply()

    var sendOnEnter: Boolean
        get() = prefs.getBoolean(SEND_ON_ENTER, false)
        set(sendOnEnter) = prefs.edit().putBoolean(SEND_ON_ENTER, sendOnEnter).apply()

    var enableDeliveryReports: Boolean
        get() = prefs.getBoolean(ENABLE_DELIVERY_REPORTS, false)
        set(enableDeliveryReports) = prefs.edit()
            .putBoolean(ENABLE_DELIVERY_REPORTS, enableDeliveryReports).apply()

    var sendLongMessageMMS: Boolean
        get() = prefs.getBoolean(SEND_LONG_MESSAGE_MMS, false)
        set(sendLongMessageMMS) = prefs.edit().putBoolean(SEND_LONG_MESSAGE_MMS, sendLongMessageMMS)
            .apply()

    var sendGroupMessageMMS: Boolean
        get() = prefs.getBoolean(SEND_GROUP_MESSAGE_MMS, false)
        set(sendGroupMessageMMS) = prefs.edit()
            .putBoolean(SEND_GROUP_MESSAGE_MMS, sendGroupMessageMMS).apply()

    var lockScreenVisibilitySetting: Int
        get() = prefs.getInt(LOCK_SCREEN_VISIBILITY, LOCK_SCREEN_SENDER_MESSAGE)
        set(lockScreenVisibilitySetting) = prefs.edit()
            .putInt(LOCK_SCREEN_VISIBILITY, lockScreenVisibilitySetting).apply()

    var mmsFileSizeLimit: Long
        get() = prefs.getLong(MMS_FILE_SIZE_LIMIT, FILE_SIZE_600_KB)
        set(mmsFileSizeLimit) = prefs.edit().putLong(MMS_FILE_SIZE_LIMIT, mmsFileSizeLimit).apply()

    /**
     * Kept in pin order so pinned rows never reshuffle by recency. A string set has no order, so the
     * order lives in its own key; the set is still written so a downgrade keeps the pins.
     */
    var pinnedConversations: Set<String>
        get() = prefs.getString(PINNED_CONVERSATIONS_ORDERED, null)
            ?.split(',')
            ?.filterTo(LinkedHashSet()) { it.isNotEmpty() }
            ?: prefs.getStringSet(PINNED_CONVERSATIONS, HashSet<String>())!!.toCollection(LinkedHashSet())
        set(pinnedConversations) = prefs.edit()
            .putString(PINNED_CONVERSATIONS_ORDERED, pinnedConversations.joinToString(","))
            .putStringSet(PINNED_CONVERSATIONS, pinnedConversations).apply()

    /**
     * Messages the user marked unread by hand, as "threadId:s|m<id>". They count as unread, but the
     * thread opens without a "new messages" divider for them.
     */
    private var manuallyUnreadMessages: Set<String>
        get() = prefs.getStringSet(MANUALLY_UNREAD_MESSAGES, HashSet<String>())!!
        set(value) = prefs.edit().putStringSet(MANUALLY_UNREAD_MESSAGES, value).apply()

    fun setManuallyUnread(threadId: Long, messageId: Long, isMms: Boolean) = synchronized(prefsLock) {
        manuallyUnreadMessages = manuallyUnreadMessages.filterNot { it.startsWith("$threadId:") }.toHashSet() +
            manualUnreadKey(threadId, messageId, isMms)
    }

    fun clearManuallyUnread(threadId: Long) = synchronized(prefsLock) {
        val current = manuallyUnreadMessages
        if (current.any { it.startsWith("$threadId:") }) {
            manuallyUnreadMessages = current.filterNot { it.startsWith("$threadId:") }.toHashSet()
        }
    }

    fun isManuallyUnread(threadId: Long, messageId: Long, isMms: Boolean) =
        manualUnreadKey(threadId, messageId, isMms) in manuallyUnreadMessages

    private fun manualUnreadKey(threadId: Long, messageId: Long, isMms: Boolean) =
        "$threadId:${if (isMms) "m" else "s"}$messageId"

    fun addPinnedConversationByThreadId(threadId: Long) {
        pinnedConversations = pinnedConversations.plus(threadId.toString())
    }

    fun addPinnedConversations(conversations: List<Conversation>) {
        pinnedConversations = pinnedConversations.plus(conversations.map { it.threadId.toString() })
    }

    fun removePinnedConversations(conversations: List<Conversation>) {
        pinnedConversations =
            pinnedConversations.minus(conversations.map { it.threadId.toString() })
    }

    /**
     * Blocked phrases, newest first, so a phrase just added sits at the top of its page, ready to fix
     * or remove. Stored as an ordered JSON list under [BLOCKED_KEYWORDS_ORDERED]. Phrases saved before
     * there was an order live in the old string set under [BLOCKED_KEYWORDS]; they read in alphabetical
     * order, and the first write moves them to the new key.
     */
    var blockedKeywords: Set<String>
        get() {
            val ordered = prefs.getString(BLOCKED_KEYWORDS_ORDERED, null)
                ?: return prefs.getStringSet(BLOCKED_KEYWORDS, emptySet())!!
                    .sortedWith(String.CASE_INSENSITIVE_ORDER).toCollection(LinkedHashSet())
            cachedBlockedKeywords?.let { (raw, parsed) -> if (raw == ordered) return parsed }
            val parsed = runCatching {
                Json.decodeFromString(BLOCKED_KEYWORD_LIST, ordered).toCollection(LinkedHashSet())
            }.getOrElse { LinkedHashSet() }
            cachedBlockedKeywords = ordered to parsed
            return parsed
        }
        set(blockedKeywords) {
            val encoded = Json.encodeToString(BLOCKED_KEYWORD_LIST, blockedKeywords.toList())
            cachedBlockedKeywords = encoded to LinkedHashSet(blockedKeywords)
            prefs.edit()
                .putString(BLOCKED_KEYWORDS_ORDERED, encoded)
                .remove(BLOCKED_KEYWORDS)
                .apply()
        }

    /**
     * Adds [keyword] trimmed at the top, the newest place. A blank phrase, or one already blocked
     * in any case, is ignored and keeps its place.
     */
    fun addBlockedKeyword(keyword: String) {
        val phrase = keyword.trim()
        val current = blockedKeywords
        if (phrase.isEmpty() || current.any { it.equals(phrase, ignoreCase = true) }) return
        blockedKeywords = linkedSetOf(phrase) + current
    }

    /** Swaps [original] for [keyword] in the same place, so an edit does not move the phrase. */
    fun replaceBlockedKeyword(original: String, keyword: String) {
        val phrase = keyword.trim()
        if (phrase.isEmpty()) return
        blockedKeywords = blockedKeywords.mapTo(LinkedHashSet()) { if (it == original) phrase else it }
    }

    fun removeBlockedKeyword(keyword: String) {
        blockedKeywords = blockedKeywords.minus(keyword)
    }

    var exportSms: Boolean
        get() = prefs.getBoolean(EXPORT_SMS, true)
        set(exportSms) = prefs.edit().putBoolean(EXPORT_SMS, exportSms).apply()

    var exportMms: Boolean
        get() = prefs.getBoolean(EXPORT_MMS, true)
        set(exportMms) = prefs.edit().putBoolean(EXPORT_MMS, exportMms).apply()

    var importSms: Boolean
        get() = prefs.getBoolean(IMPORT_SMS, true)
        set(importSms) = prefs.edit().putBoolean(IMPORT_SMS, importSms).apply()

    var importMms: Boolean
        get() = prefs.getBoolean(IMPORT_MMS, true)
        set(importMms) = prefs.edit().putBoolean(IMPORT_MMS, importMms).apply()

    var wasDbCleared: Boolean
        get() = prefs.getBoolean(WAS_DB_CLEARED, false)
        set(wasDbCleared) = prefs.edit().putBoolean(WAS_DB_CLEARED, wasDbCleared).apply()

    /** The first import copied every thread's recent messages into Room, which search reads. */
    var messagesImported: Boolean
        get() = prefs.getBoolean(MESSAGES_IMPORTED, false)
        set(messagesImported) = prefs.edit().putBoolean(MESSAGES_IMPORTED, messagesImported).apply()

    /**
     * `"threadId:attempts"` entries for message-import failures. Cleared when import finishes.
     * See [ImportFailureLedger].
     */
    var importThreadFailures: Set<String>
        get() = prefs.getStringSet(IMPORT_THREAD_FAILURES, emptySet()) ?: emptySet()
        set(importThreadFailures) = prefs.edit()
            .putStringSet(IMPORT_THREAD_FAILURES, HashSet(importThreadFailures))
            .apply()

    /** Thread ids whose messages were read successfully (including empty). Cleared when import finishes. */
    var importHandledThreads: Set<String>
        get() = prefs.getStringSet(IMPORT_HANDLED_THREADS, emptySet()) ?: emptySet()
        set(importHandledThreads) = prefs.edit()
            .putStringSet(IMPORT_HANDLED_THREADS, HashSet(importHandledThreads))
            .apply()

    /**
     * Telephony changed while another app was the default SMS app, so the next provider reconcile
     * must skip the dirty-check. Stored rather than held in memory: the broadcast that sets it often
     * wakes a process that dies before the inbox opens. Owned by [InboxRepository].
     */
    var forceReconcilePending: Boolean
        get() = prefs.getBoolean(FORCE_RECONCILE_PENDING, false)
        set(forceReconcilePending) = prefs.edit().putBoolean(FORCE_RECONCILE_PENDING, forceReconcilePending).apply()

    var keyboardHeight: Int
        get() = prefs.getInt(SOFT_KEYBOARD_HEIGHT, context.getDefaultKeyboardHeight())
        set(keyboardHeight) = prefs.edit().putInt(SOFT_KEYBOARD_HEIGHT, keyboardHeight).apply()

    /** On unless the person turned it off: a deletion can then be undone for 30 days. */
    var useRecycleBin: Boolean
        get() = prefs.getBoolean(USE_RECYCLE_BIN, true)
        set(useRecycleBin) = prefs.edit().putBoolean(USE_RECYCLE_BIN, useRecycleBin).apply()

    var lastRecycleBinCheck: Long
        get() = prefs.getLong(LAST_RECYCLE_BIN_CHECK, 0L)
        set(lastRecycleBinCheck) = prefs.edit().putLong(LAST_RECYCLE_BIN_CHECK, lastRecycleBinCheck)
            .apply()

    var isArchiveAvailable: Boolean
        get() = prefs.getBoolean(IS_ARCHIVE_AVAILABLE, true)
        set(isArchiveAvailable) = prefs.edit().putBoolean(IS_ARCHIVE_AVAILABLE, isArchiveAvailable)
            .apply()

    var customNotifications: Set<String>
        get() = prefs.getStringSet(CUSTOM_NOTIFICATIONS, HashSet<String>())!!
        set(customNotifications) = prefs.edit()
            .putStringSet(CUSTOM_NOTIFICATIONS, customNotifications).apply()

    fun addCustomNotificationsByThreadId(threadId: Long) {
        customNotifications = customNotifications.plus(threadId.toString())
    }

    fun removeCustomNotificationsByThreadId(threadId: Long) {
        customNotifications = customNotifications.minus(threadId.toString())
    }

    var lastBlockedKeywordExportPath: String
        get() = prefs.getString(LAST_BLOCKED_KEYWORD_EXPORT_PATH, "")!!
        set(lastBlockedNumbersExportPath) = prefs.edit()
            .putString(LAST_BLOCKED_KEYWORD_EXPORT_PATH, lastBlockedNumbersExportPath).apply()

    var keepConversationsArchived: Boolean
        get() = prefs.getBoolean(KEEP_CONVERSATIONS_ARCHIVED, false)
        set(keepConversationsArchived) = prefs.edit()
            .putBoolean(KEEP_CONVERSATIONS_ARCHIVED, keepConversationsArchived).apply()

    // On by default: ads reach the inbox otherwise. Codes, bank and receipt SMS and contacts are never
    // filtered (see RuleBasedFilter), and a filtered SMS stays reviewable in Spam. A stored
    // choice, including an explicit off, wins.
    var ruleFilterEnabled: Boolean
        get() = prefs.getBoolean(RULE_FILTER_ENABLED, true)
        set(ruleFilterEnabled) = prefs.edit().putBoolean(RULE_FILTER_ENABLED, ruleFilterEnabled).apply()

    /** The local rule filter's patterns; see [SpamPatterns]. Unedited groups follow the defaults. */
    var spamPatterns: SpamPatterns
        get() {
            val raw = prefs.getString(SPAM_PATTERNS, null)
            cachedPatterns?.let { (stored, parsed) -> if (stored == raw) return parsed }
            return SpamPatterns.fromJson(raw).also { cachedPatterns = raw to it }
        }
        set(spamPatterns) {
            val encoded = spamPatterns.toJson()
            cachedPatterns = encoded to spamPatterns
            prefs.edit().putString(SPAM_PATTERNS, encoded).apply()
        }

    var allowedNumbers: Set<String>
        get() = prefs.getStringSet(ALLOWED_NUMBERS, HashSet<String>())!!
        set(allowedNumbers) = prefs.edit().putStringSet(ALLOWED_NUMBERS, allowedNumbers).apply()

    // Allowing and blocking replace each other, so the latest decision about a sender wins.
    fun addAllowedNumber(number: String) {
        synchronized(prefsLock) {
            val sender = senderKey(number).ifEmpty { return }
            val nextSpam = spamNumbers.filterNot { it.isSameNumber(sender) }.toSet()
            val nextAllowed = allowedNumbers + sender
            prefs.edit()
                .putStringSet(SPAM_NUMBERS, nextSpam)
                .putStringSet(ALLOWED_NUMBERS, nextAllowed)
                .apply()
        }
    }

    /** Removes every stored form of [number] from the never-spam allowlist. */
    fun removeAllowedNumber(number: String) = synchronized(prefsLock) {
        allowedNumbers = allowedNumbers.filterNot { it.isSameNumber(number) }.toSet()
    }

    /** Senders the user blocked in the app. Their SMS are still stored, but go to Spam. */
    var spamNumbers: Set<String>
        get() = prefs.getStringSet(SPAM_NUMBERS, HashSet<String>())!!
        set(spamNumbers) = prefs.edit().putStringSet(SPAM_NUMBERS, spamNumbers).apply()

    fun addSpamNumber(number: String) {
        synchronized(prefsLock) {
            val sender = senderKey(number).ifEmpty { return }
            val nextAllowed = allowedNumbers.filterNot { it.isSameNumber(sender) }.toSet()
            val nextSpam = spamNumbers + sender
            prefs.edit()
                .putStringSet(ALLOWED_NUMBERS, nextAllowed)
                .putStringSet(SPAM_NUMBERS, nextSpam)
                .apply()
        }
    }

    /** A typed sender as stored: a number as its [canonicalNumber] digits, a name as typed, trimmed. */
    private fun senderKey(number: String) = number.canonicalNumber() ?: number.trim()

    /** Unblocks every stored form of [number], so "+1 555 0183" also clears "5550183". */
    fun removeSpamNumber(number: String) = synchronized(prefsLock) {
        spamNumbers = spamNumbers.filterNot { it.isSameNumber(number) }.toSet()
    }

    /** The locked chats' code, as "salt:hash"; see [ChatLock]. */
    var chatLockHash: String
        get() = prefs.getString(CHAT_LOCK_HASH, "")!!
        set(value) = prefs.edit().putString(CHAT_LOCK_HASH, value).apply()

    /** One-time codes go to the recycle bin a day after they came; see [CodeCleanup]. Off by default. */
    var deleteOldCodes: Boolean
        get() = prefs.getBoolean(DELETE_OLD_CODES, false)
        set(value) = prefs.edit().putBoolean(DELETE_OLD_CODES, value).apply()

    var lastCodeCleanup: Long
        get() = prefs.getLong(LAST_CODE_CLEANUP, 0)
        set(value) = prefs.edit().putLong(LAST_CODE_CLEANUP, value).apply()

    /** Seconds a message waits after Send, while Undo can still stop it; 0 sends at once. */
    var undoSendSeconds: Int
        get() = prefs.getInt(UNDO_SEND_SECONDS, 0)
        set(value) = prefs.edit().putInt(UNDO_SEND_SECONDS, value).apply()

    /** The folder a backup is written to every week, or empty when that is off; see [WeeklyBackup]. */
    var weeklyBackupFolder: String
        get() = prefs.getString(WEEKLY_BACKUP_FOLDER, "")!!
        set(value) = prefs.edit().putString(WEEKLY_BACKUP_FOLDER, value).apply()

    var lastWeeklyBackup: Long
        get() = prefs.getLong(LAST_WEEKLY_BACKUP, 0)
        set(value) = prefs.edit().putLong(LAST_WEEKLY_BACKUP, value).apply()

    var swipeLeftAction: SwipeAction
        get() = SwipeAction.fromId(prefs.getInt(SWIPE_LEFT_ACTION, SwipeAction.ARCHIVE.id))
        set(swipeLeftAction) = prefs.edit().putInt(SWIPE_LEFT_ACTION, swipeLeftAction.id).apply()

    var swipeRightAction: SwipeAction
        get() = SwipeAction.fromId(prefs.getInt(SWIPE_RIGHT_ACTION, SwipeAction.ARCHIVE.id))
        set(swipeRightAction) = prefs.edit().putInt(SWIPE_RIGHT_ACTION, swipeRightAction.id).apply()

    var mutedConversations: Set<String>
        get() = prefs.getStringSet(MUTED_CONVERSATIONS, HashSet<String>())!!
        set(mutedConversations) = prefs.edit().putStringSet(MUTED_CONVERSATIONS, mutedConversations).apply()

    /** "threadId:millis" for the muted conversations whose alerts come back by themselves. */
    private var mutedUntil: Set<String>
        get() = prefs.getStringSet(MUTED_UNTIL, emptySet())!!
        set(value) = prefs.edit().putStringSet(MUTED_UNTIL, value).apply()

    /** When [threadId]'s alerts come back, or null when it is not muted for a time. */
    fun mutedUntil(threadId: Long): Long? =
        mutedUntil.firstOrNull { it.startsWith("$threadId:") }?.substringAfter(':')?.toLongOrNull()

    fun isConversationMuted(threadId: Long, now: Long = System.currentTimeMillis()): Boolean =
        mutedConversations.contains(threadId.toString()) && (mutedUntil(threadId) ?: Long.MAX_VALUE) > now

    /** Mutes or unmutes [threadId]; a mute with [until] ends by itself at that time. */
    fun setConversationMuted(threadId: Long, muted: Boolean, until: Long? = null) = synchronized(prefsLock) {
        val id = threadId.toString()
        val nextMuted = if (muted) mutedConversations.plus(id) else mutedConversations.minus(id)
        val nextUntil = mutedUntil.filterNot { it.startsWith("$id:") }.toSet() +
            setOfNotNull(until?.takeIf { muted }?.let { "$id:$it" })
        prefs.edit()
            .putStringSet(MUTED_CONVERSATIONS, nextMuted)
            .putStringSet(MUTED_UNTIL, nextUntil)
            .apply()
    }

    // ponytail: entries are not pruned when a message is deleted. Prune on delete if these ever grow large.
    var starredMessages: Set<String>
        get() = prefs.getStringSet(STARRED_MESSAGES, HashSet<String>())!!
        set(starredMessages) = prefs.edit().putStringSet(STARRED_MESSAGES, starredMessages).apply()

    // Legacy keys omitted the provider type. Keep them as SMS; MMS entries need to be starred again.
    private fun messageKey(messageId: Long, isMMS: Boolean) = if (isMMS) "mms:$messageId" else messageId.toString()

    fun isMessageStarred(messageId: Long, isMMS: Boolean) = starredMessages.contains(messageKey(messageId, isMMS))

    fun setMessageStarred(messageId: Long, isMMS: Boolean, starred: Boolean) = synchronized(prefsLock) {
        val id = messageKey(messageId, isMMS)
        starredMessages = if (starred) starredMessages.plus(id) else starredMessages.minus(id)
    }

    /** SMS has no reaction channel, so reactions stay on this device. Keys include the provider type; legacy numeric keys remain SMS keys. */
    private var messageReactions: Set<String>
        get() = prefs.getStringSet(MESSAGE_REACTIONS, HashSet<String>())!!
        set(messageReactions) = prefs.edit().putStringSet(MESSAGE_REACTIONS, messageReactions).apply()

    fun getMessageReaction(messageId: Long, isMMS: Boolean): String? {
        val prefix = "${messageKey(messageId, isMMS)}:"
        return messageReactions.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
    }

    fun setMessageReaction(messageId: Long, isMMS: Boolean, emoji: String?) = synchronized(prefsLock) {
        val prefix = "${messageKey(messageId, isMMS)}:"
        val others = messageReactions.filterNotTo(HashSet()) { it.startsWith(prefix) }
        messageReactions = if (emoji == null) others else others.plus("$prefix$emoji")
    }

    /** A list a feature keeps as JSON under [key]; empty when nothing is stored or it cannot be read. */
    internal fun <T> storedList(key: String, item: KSerializer<T>): List<T> = prefs.getString(key, null)
        ?.let { stored -> runCatching { Json.decodeFromString(ListSerializer(item), stored) }.getOrNull() }
        .orEmpty()

    internal fun hasStored(key: String) = prefs.contains(key)

    internal fun <T> storeList(key: String, item: KSerializer<T>, list: List<T>) =
        prefs.edit().putString(key, Json.encodeToString(ListSerializer(item), list)).apply()

    var recentSearches: List<String>
        get() = prefs.getString(RECENT_SEARCHES, "")!!.split('\n').filter { it.isNotBlank() }
        set(recentSearches) = prefs.edit()
            .putString(
                RECENT_SEARCHES,
                recentSearches.map(::sanitizeSearchEntry).filter { it.isNotBlank() }.joinToString("\n"),
            )
            .apply()

    fun addRecentSearch(query: String) {
        synchronized(prefsLock) {
            val clean = sanitizeSearchEntry(query)
            if (clean.isBlank()) return
            recentSearches = (listOf(clean) + recentSearches.filterNot { it.equals(clean, ignoreCase = true) })
                .take(MAX_RECENT_SEARCHES)
        }
    }

    fun removeRecentSearch(query: String) = synchronized(prefsLock) {
        val clean = sanitizeSearchEntry(query)
        val key = SearchQuery(clean).key
        recentSearches = recentSearches.filterNot { it.equals(clean, ignoreCase = true) }
        openedSearchResults = openedSearchResults.filterNot { it.substringAfter(' ', "") == key }
    }

    /** What was opened from search, newest first, one "threadId query" for each time. Never leaves the phone. */
    private var openedSearchResults: List<String>
        get() = prefs.getString(OPENED_SEARCH_RESULTS, "")!!.split('\n').filter { it.isNotBlank() }
        set(value) = prefs.edit().putString(OPENED_SEARCH_RESULTS, value.joinToString("\n")).apply()

    fun addOpenedSearchResult(query: String, threadId: Long) {
        synchronized(prefsLock) {
            val key = sanitizeSearchEntry(SearchQuery(query).key)
            if (key.isBlank()) return
            openedSearchResults = (listOf("$threadId $key") + openedSearchResults)
                .take(MAX_OPENED_SEARCH_RESULTS)
        }
    }

    /** How often each thread was opened from [query], however it was spelled. */
    fun openedFromSearch(query: String): Map<Long, Int> {
        val key = sanitizeSearchEntry(SearchQuery(query).key)
        return openedSearchResults.mapNotNull { entry ->
            val parts = entry.split(' ', limit = 2)
            if (parts.size != 2 || parts[1] != key) return@mapNotNull null
            parts[0].toLongOrNull()
        }.groupingBy { it }.eachCount()
    }

    fun clearSearchHistory() = synchronized(prefsLock) {
        recentSearches = emptyList()
        openedSearchResults = emptyList()
    }

    private fun sanitizeSearchEntry(value: String): String =
        value.replace('\r', ' ').replace('\n', ' ').trim()
}

/**
 * Matches "0912 345 6789" or «۰۹۱۲۳۴۵۶۷۸۹» against "+98912…", but not the panel line
 * "50009121234567"; sender names like "HAMRAH_AVAL" must match exactly. See [isSameNumber].
 */
fun Collection<String>.containsNumber(number: String): Boolean = any { it.isSameNumber(number) }
