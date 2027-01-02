package com.afsh.messages.helpers

import java.security.SecureRandom

const val THREAD_ID = "thread_id"
const val THREAD_TITLE = "thread_title"
const val THREAD_TEXT = "thread_text"
const val THREAD_NUMBER = "thread_number"
const val THREAD_ATTACHMENT_URI = "thread_attachment_uri"
const val THREAD_ATTACHMENT_URIS = "thread_attachment_uris"
const val OPEN_SPAM = "open_spam"
const val SEARCHED_MESSAGE_ID = "searched_message_id"
const val SEARCHED_MESSAGE_IS_MMS = "searched_message_is_mms"
const val USE_SIM_ID_PREFIX = "use_sim_id_"
const val NOTIFICATION_CHANNEL_ID = "messages"
const val SHOW_CHARACTER_COUNTER = "show_character_counter"
const val THEME_DEFAULTS_APPLIED = "theme_defaults_applied"
const val APP_ICON = "app_icon"
const val SHOW_INBOX_UNREAD_COUNT = "show_inbox_unread_count"
const val CALENDAR_SYSTEM = "calendar_system"
const val USE_SIMPLE_CHARACTERS = "use_simple_characters"
const val SEND_ON_ENTER = "send_on_enter"
const val LOCK_SCREEN_VISIBILITY = "lock_screen_visibility"
const val ENABLE_DELIVERY_REPORTS = "enable_delivery_reports"
const val SEND_LONG_MESSAGE_MMS = "send_long_message_mms"
const val SEND_GROUP_MESSAGE_MMS = "send_group_message_mms"
const val MMS_FILE_SIZE_LIMIT = "mms_file_size_limit"
const val PINNED_CONVERSATIONS = "pinned_conversations"
const val BLOCKED_KEYWORDS = "blocked_keywords"
const val BLOCKED_KEYWORDS_ORDERED = "blocked_keywords_ordered"
const val LAST_BLOCKED_KEYWORD_EXPORT_PATH = "last_blocked_keyword_export_path"
const val EXPORT_SMS = "export_sms"
const val EXPORT_MMS = "export_mms"
const val JSON_FILE_EXTENSION = ".json"
const val JSON_MIME_TYPE = "application/json"
const val XML_MIME_TYPE = "text/xml"
const val TXT_MIME_TYPE = "text/plain"
const val IMPORT_SMS = "import_sms"
const val IMPORT_MMS = "import_mms"
const val WAS_DB_CLEARED = "was_db_cleared_4"
const val MESSAGES_IMPORTED = "messages_imported"
const val IMPORT_THREAD_FAILURES = "import_thread_failures"
const val IMPORT_HANDLED_THREADS = "import_handled_threads"
const val FORCE_RECONCILE_PENDING = "force_reconcile_pending"
const val EXTRA_VCARD_URI = "vcard"
const val SCHEDULED_MESSAGE_ID = "scheduled_message_id"
const val SOFT_KEYBOARD_HEIGHT = "soft_keyboard_height"
const val IS_MMS = "is_mms"
const val MESSAGE_ID = "message_id"
const val OTP_CODE = "otp_code"
const val USE_RECYCLE_BIN = "use_recycle_bin"
const val LAST_RECYCLE_BIN_CHECK = "last_recycle_bin_check"
const val IS_RECYCLE_BIN = "is_recycle_bin"
const val IS_ARCHIVE_AVAILABLE = "is_archive_available"
const val CUSTOM_NOTIFICATIONS = "custom_notifications"
const val IS_LAUNCHED_FROM_SHORTCUT = "is_launched_from_shortcut"
const val KEEP_CONVERSATIONS_ARCHIVED = "keep_conversations_archived"
const val RULE_FILTER_ENABLED = "rule_filter_enabled"
const val SPAM_PATTERNS = "spam_patterns"
const val ALLOWED_NUMBERS = "allowed_numbers"
const val SPAM_NUMBERS = "spam_numbers"
const val SWIPE_LEFT_ACTION = "swipe_left_action"
const val SWIPE_RIGHT_ACTION = "swipe_right_action"
const val PINNED_CONVERSATIONS_ORDERED = "pinned_conversations_ordered"
const val MANUALLY_UNREAD_MESSAGES = "manually_unread_messages"
const val MUTED_CONVERSATIONS = "muted_conversations"
const val STARRED_MESSAGES = "starred_messages"
const val MESSAGE_REACTIONS = "message_reactions"
const val RECENT_SEARCHES = "recent_searches"
const val OPENED_SEARCH_RESULTS = "opened_search_results"
const val INBOX_FILTER = "inbox_filter"
const val OPEN_THREAD_SEARCH = "open_thread_search"
const val OPEN_MANAGE_PEOPLE = "open_manage_people"
const val MAX_RECENT_SEARCHES = 5
const val MAX_OPENED_SEARCH_RESULTS = 200

/** Longer than Snackbar.LENGTH_LONG (2.75s); the inbox swipe undo needs to survive a glance away. */
const val SWIPE_UNDO_DURATION_MS = 5000

/** Undo duration for instrumented tests to avoid racing the undo window on large inboxes. */
@JvmField var testUndoDurationMs: Int? = null

// blocked message reasons
const val BLOCK_REASON_KEYWORD = 1
const val BLOCK_REASON_NUMBER = 2
const val BLOCK_REASON_AI = 3
const val BLOCK_REASON_RULE = 4

private const val PATH = "com.afsh.messages.action."
const val MARK_AS_READ = PATH + "mark_as_read"
const val REPLY = PATH + "reply"

// view types for the thread list view
const val THREAD_DATE_TIME = 1
const val THREAD_RECEIVED_MESSAGE = 2
const val THREAD_SENT_MESSAGE = 3
const val THREAD_SENT_MESSAGE_ERROR = 4
const val THREAD_SENT_MESSAGE_SENT = 5
const val THREAD_SENT_MESSAGE_SENDING = 6
const val THREAD_UNREAD_SEPARATOR = 7
const val THREAD_TYPE_BITS = 4
const val THREAD_KEY_BITS = Long.SIZE_BITS - THREAD_TYPE_BITS
const val THREAD_TYPE_SHIFT = THREAD_KEY_BITS
const val THREAD_KEY_MASK = (1L shl THREAD_KEY_BITS) - 1

// view types for attachment list
const val ATTACHMENT_DOCUMENT = 7
const val ATTACHMENT_MEDIA = 8
const val ATTACHMENT_VCARD = 9

// lock screen visibility constants
const val LOCK_SCREEN_SENDER_MESSAGE = 1
const val LOCK_SCREEN_SENDER = 2
const val LOCK_SCREEN_NOTHING = 3

/** Whether a locked phone may show who a message is from, under lock-screen [visibility]. Unknown values show nothing. */
fun lockScreenShowsSender(visibility: Int) = visibility == LOCK_SCREEN_SENDER_MESSAGE || visibility == LOCK_SCREEN_SENDER

/** Whether a locked phone may show what a message says, a code in it included, under lock-screen [visibility]. */
fun lockScreenShowsMessage(visibility: Int) = visibility == LOCK_SCREEN_SENDER_MESSAGE

const val FILE_SIZE_NONE = -1L
const val FILE_SIZE_100_KB = 102_400L
const val FILE_SIZE_200_KB = 204_800L
const val FILE_SIZE_300_KB = 307_200L
const val FILE_SIZE_600_KB = 614_400L
const val FILE_SIZE_1_MB = 1_048_576L
const val FILE_SIZE_2_MB = 2_097_152L

const val MESSAGES_LIMIT = 50
const val MAX_MESSAGE_LENGTH = 5000

// intent launch request codes
const val PICK_PHOTO_INTENT = 42
const val PICK_VIDEO_INTENT = 49
const val PICK_SAVE_FILE_INTENT = 43
const val CAPTURE_PHOTO_INTENT = 44
const val CAPTURE_VIDEO_INTENT = 45
const val CAPTURE_AUDIO_INTENT = 46
const val PICK_DOCUMENT_INTENT = 47
const val PICK_CONTACT_INTENT = 48
const val PICK_SAVE_DIR_INTENT = 50

const val BLOCKED_KEYWORDS_EXPORT_DELIMITER = ","
const val BLOCKED_KEYWORDS_EXPORT_EXTENSION = ".txt"

private const val DEFAULT_RANDOM_ID_LENGTH = 9
private const val MIN_RANDOM_ID_LENGTH = 1
private const val MAX_RANDOM_ID_LENGTH = 18
private const val DECIMAL_BASE = 10L
private val secureRandom = SecureRandom()

/** Not to be used with real messages persisted in the telephony db. This is for internal use only (e.g. scheduled messages, notification ids etc). */
fun generateRandomId(length: Int = DEFAULT_RANDOM_ID_LENGTH): Long {
    val digits = length.coerceIn(MIN_RANDOM_ID_LENGTH, MAX_RANDOM_ID_LENGTH)
    var min = 1L
    repeat(digits - 1) { min *= DECIMAL_BASE }
    val span = if (digits == MAX_RANDOM_ID_LENGTH) Long.MAX_VALUE - min else (min * DECIMAL_BASE) - min
    val offset = (secureRandom.nextLong() and Long.MAX_VALUE) % span
    return min + offset
}

fun generateStableId(type: Int, key: Long): Long {
    require(type in 0 until (1 shl THREAD_TYPE_BITS))
    return (type.toLong() shl THREAD_TYPE_SHIFT) or (key and THREAD_KEY_MASK)
}
const val DEFAULT_NUMBERS = "default_numbers"
const val MUTED_UNTIL = "muted_until"
const val CHAT_LOCK_HASH = "chat_lock_hash"
const val DELETE_OLD_CODES = "delete_old_codes"
const val LAST_CODE_CLEANUP = "last_code_cleanup"
const val UNDO_SEND_SECONDS = "undo_send_seconds"
const val WEEKLY_BACKUP_FOLDER = "weekly_backup_folder"
const val LAST_WEEKLY_BACKUP = "last_weekly_backup"
