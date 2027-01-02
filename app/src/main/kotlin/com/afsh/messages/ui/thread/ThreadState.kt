package com.afsh.messages.ui.thread

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.afsh.messages.R
import com.afsh.messages.helpers.PinnedMessage
import com.afsh.messages.helpers.ScheduleRepeat
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.AttachmentSelection
import com.afsh.messages.models.Message
import com.afsh.messages.models.ThreadItem
import com.afsh.messages.ui.components.AfshIcon

@Immutable
data class ThreadHeaderState(
    val title: String = "",
    val subtitle: String = "",
    val photoUri: String = "",
    val isGroup: Boolean = false,
    val canDial: Boolean = false,
    val actions: List<ThreadMenuAction> = emptyList(),
    /** The contact's numbers when it has more than one, this conversation's among them; else empty. */
    val numbers: List<NumberOption> = emptyList(),
)

/** One of the contact's numbers, as the header's number sheet lists it. */
@Immutable
data class NumberOption(
    val number: String,
    /** "Mobile", "Work", or the last digits when that is all that tells them apart. */
    val label: String,
    /** When its conversation last had a message, already worded; null when nothing was ever sent there. */
    val lastMessage: String?,
    val current: Boolean,
)

/** Direction for stepping through in-conversation search matches (newest-first list). */
enum class SearchDirection { OLDER, NEWER }

/** In-conversation search results shown by the floating pills and bubble highlights. */
@Immutable
data class ThreadSearchState(
    val query: String = "",
    /** [Message.getStableId]s of matching messages, newest first (SMS and MMS ids can collide). */
    val matchKeys: List<Long> = emptyList(),
    /** 0-based index into [matchKeys] for the focused match, or -1 when empty. */
    val currentIndex: Int = -1,
    /** True once a search for [query] has finished (so 0 matches shows "No matches"). */
    val searched: Boolean = false,
) {
    /** [Message.getStableId] of the currently focused match, or null when none. */
    val activeKey: Long? get() = matchKeys.getOrNull(currentIndex)
    val total: Int get() = matchKeys.size
}

/** Next unread inbox conversation reachable by pulling up at the bottom of the timeline. */
@Immutable
data class NextUnreadThread(
    val threadId: Long,
    val title: String,
    val phoneNumber: String,
)

@Immutable
data class ThreadUiState(
    val header: ThreadHeaderState = ThreadHeaderState(),
    /** Chronological, as built by [com.afsh.messages.models.buildThreadItems]. */
    val items: List<ThreadItem> = emptyList(),
    /** [Message.getStableId]s: SMS and MMS ids are separate sequences and can collide. */
    val selected: Set<Long> = emptySet(),
    val starred: Set<Long> = emptySet(),
    val spamReasons: Map<Long, Int> = emptyMap(),
    /** SIM slot label ("1", "2") by subscription id; empty on single-SIM phones, where it says nothing. */
    val simLabels: Map<Int, String> = emptyMap(),
    val isGroup: Boolean = false,
    val isRecycleBin: Boolean = false,
    val searching: Boolean = false,
    val search: ThreadSearchState = ThreadSearchState(),
    /** True while an opening scroll away from the bottom is still resolving, so the timeline stays hidden until it lands. */
    val awaitingLanding: Boolean = false,
    val initialScroll: InitialScroll? = null,
    val scrollRequest: ScrollRequest? = null,
    /** Set once the provider confirms the thread has no messages (design 79). */
    val empty: Boolean = false,
    /** First name for "Say hello to …" and the composer hint; empty for groups and bare numbers. */
    val firstName: String = "",
    /** Slot of the SIM that sends and retries ("1", "2"); 0 on single-SIM phones, which show no switcher. */
    val sendSim: Int = 0,
    /** The next unread inbox conversation to jump to when pulling up at the bottom; null when none. */
    val nextUnread: NextUnreadThread? = null,
    val extras: ThreadExtras = ThreadExtras(),
    /** The pinned message the banner shows for where the reader is; null when none is above. */
    val pinnedShown: PinnedMessage? = null,
) {
    val selecting get() = selected.isNotEmpty()
    val hideForLanding get() = awaitingLanding || initialScroll != null
    val selectedMessages get() = items.filterIsInstance<Message>().filter { it.getStableId() in selected }

    fun isStarred(message: Message) = message.starKey() in starred
    fun isPinned(message: Message) =
        extras.pinned.any { it.messageId == message.id && it.isMms == message.isMMS }
    fun spamReason(message: Message) = if (message.isMMS) null else spamReasons[message.id]
}

/** What the conversation keeps beside its messages. */
@Immutable
data class ThreadExtras(
    /** The conversation's pinned messages, oldest first. */
    val pinned: List<PinnedMessage> = emptyList(),
    /** How often each repeating scheduled message goes, by message id. */
    val repeats: Map<Long, ScheduleRepeat> = emptyMap(),
    /** The one other person is in contacts, so their messages are not doubted as scams. */
    val savedContact: Boolean = false,
)

/** Everything the composer shows apart from the text, which the activity keeps as its own state. */
@Immutable
data class ComposerState(
    /** False in the Recycle Bin and while a whole-thread delete waits for its Undo. */
    val visible: Boolean = true,
    /** False for letter short codes, which cannot receive replies (design 78). */
    val canReply: Boolean = true,
    /** Android blocks the sender: the composer stays, switched off, with Unblock above it (67). */
    val blocked: Boolean = false,
    /** How many people each get an SMS of their own from this group's messages; 0 when they share one conversation. */
    val separateSms: Int = 0,
    /** The sender is always spam: replies still work, and a notice says where their messages go. */
    val alwaysSpam: Boolean = false,
    val attachments: List<AttachmentSelection> = emptyList(),
    /** Empty unless the phone has two or more SIMs. */
    val sims: List<SimOption> = emptyList(),
    val simIndex: Int = 0,
    val isMms: Boolean = false,
    /** SMS parts and characters left in the last one; parts is 0 while the length pill stays hidden (R6-45). */
    val smsParts: Int = 0,
    val smsLeft: Int = 0,
    /** The picked send time, or null when sending now. */
    val scheduledAt: String? = null,
    /** A message that was sent but can still be taken back. */
    val pendingSend: PendingSend? = null,
    /** A new value moves focus to the field and opens the keyboard. */
    val focusRequest: Int = 0,
) {
    /** Nothing sends while an image is still compressing, caption or not. */
    fun hasContent(text: String) = (text.isNotEmpty() || attachments.isNotEmpty()) && attachments.none { it.isPending }
}

/** [text] goes in [secondsLeft] seconds unless Undo stops it. */
@Immutable
data class PendingSend(val text: String, val secondsLeft: Int)

@Immutable
data class SimOption(val slot: Int, val label: String)

sealed interface ComposerEvent {
    data object Send : ComposerEvent
    data object Dictate : ComposerEvent
    data class Attach(val option: AttachOption) : ComposerEvent
    /** Pick or change the send time. */
    data object Schedule : ComposerEvent
    data object CancelSchedule : ComposerEvent
    /** Undo on a message that has not gone yet. */
    data object UndoSend : ComposerEvent
    /** The switcher is a toggle (R6-42): each tap moves to the next SIM. */
    data object NextSim : ComposerEvent
    data class RemoveAttachment(val attachment: AttachmentSelection) : ComposerEvent
    data class OpenAttachment(val attachment: AttachmentSelection) : ComposerEvent
    data object ReplyInfo : ComposerEvent
    /** Unblock on the blocked composer. */
    data object Unblock : ComposerEvent
    /** Change on the separate-SMS notice: one SMS each, or one group conversation over MMS. */
    data object GroupMode : ComposerEvent
    /** Change on the always-spam notice: the Spam and blocking sheet. */
    data object SpamAndBlocking : ComposerEvent
}

/**
 * Declaration order is the attach sheet's order (design 11). Contact and Send later lead: they are
 * plain SMS, and where MMS is unavailable they are the only options that work.
 */
enum class AttachOption(@StringRes val title: Int, @StringRes val subtitle: Int, val icon: AfshIcon) {
    CONTACT(R.string.attach_contact, R.string.attach_contact_text, AfshIcon.Person),
    SEND_LATER(R.string.composer_send_later, R.string.attach_send_later_text, AfshIcon.Schedule),
    QUICK_REPLY(R.string.quick_replies, R.string.quick_replies_text, AfshIcon.QuickReply),
    PHOTO(R.string.attach_photos, R.string.attach_photos_text, AfshIcon.Image),
    CAMERA(R.string.attach_camera, R.string.attach_camera_text, AfshIcon.Camera),
    VIDEO(R.string.attach_video, R.string.attach_video_text, AfshIcon.Video),
    RECORD_VIDEO(R.string.attach_record_video, R.string.attach_record_video_text, AfshIcon.RecordVideo),
    AUDIO(R.string.attach_audio, R.string.attach_audio_text, AfshIcon.Microphone),
    FILE(R.string.attach_file, R.string.attach_file_text, AfshIcon.Document),
}

/** Matches [com.afsh.messages.helpers.Config.isMessageStarred]'s key space: MMS and SMS ids can collide. */
fun Message.starKey() = if (isMMS) -id else id

/** Where the list lands once the provider's messages are in. Runs once per screen. */
sealed interface InitialScroll {
    /** The "New messages" divider in the upper viewport, unless every unread message already fits on screen. */
    data object FirstUnread : InitialScroll

    data class Message(val messageId: Long, val isMms: Boolean) : InitialScroll
}

/** [nonce] makes a repeat of the same request a new value. */
sealed interface ScrollRequest {
    val nonce: Long

    data class Bottom(override val nonce: Long, val smooth: Boolean) : ScrollRequest
    /** [isMms] null matches either provider, for ids that arrive without one. */
    data class ToMessage(override val nonce: Long, val messageId: Long, val isMms: Boolean? = null) : ScrollRequest {
        fun matches(message: com.afsh.messages.models.Message) = message.id == messageId && (isMms == null || message.isMMS == isMms)
    }
}

sealed interface ThreadEvent {
    data object Back : ThreadEvent
    data object ClearSelection : ThreadEvent
    data object OpenDetails : ThreadEvent
    data object Dial : ThreadEvent
    /** Go on in the same contact's conversation on [number], taking the unsent text along. */
    data class SwitchNumber(val number: String) : ThreadEvent
    data class Menu(val action: ThreadMenuAction) : ThreadEvent
    data class SearchSubmit(val query: String) : ThreadEvent
    data object SearchOlder : ThreadEvent
    data object SearchNewer : ThreadEvent
    data object SearchChanged : ThreadEvent
    data object SearchClose : ThreadEvent

    data class ToggleSelection(val message: Message) : ThreadEvent
    data class Act(val action: MessageAction, val messages: List<Message>) : ThreadEvent
    data class Retry(val message: Message) : ThreadEvent
    /** A link whose address is odd, or in a message that looks like a scam: ask before it opens. */
    data class RiskyLink(val url: String) : ThreadEvent
    data class OpenPinned(val pinned: PinnedMessage) : ThreadEvent
    data class Unpin(val pinned: PinnedMessage) : ThreadEvent
    /** The dates of the oldest and newest messages on screen. */
    data class VisibleDates(val dates: IntRange) : ThreadEvent
    /** The failed bubble's switcher (R6-46): changes the SIM a retry uses, never sends. */
    data object NextSim : ThreadEvent
    data class OpenAttachment(val message: Message, val attachment: Attachment) : ThreadEvent
    data class CopyText(val text: String) : ThreadEvent
    /** What to do with a phone number found in a message. */
    data class Number(val number: String, val action: NumberAction) : ThreadEvent

    data object JumpToLatest : ThreadEvent
    data class OpenNextUnread(val next: NextUnreadThread) : ThreadEvent
    data object LoadOlder : ThreadEvent
    data class Viewport(val atBottom: Boolean, val newestVisible: Boolean, val scrolling: Boolean) : ThreadEvent
    data object InitialScrollSettled : ThreadEvent
    data class JumpSettled(val nonce: Long) : ThreadEvent
}

/** A tapped phone number's sheet, in order. */
enum class NumberAction(@StringRes val label: Int, val icon: AfshIcon) {
    CALL(com.afsh.commons.R.string.call, AfshIcon.Call),
    MESSAGE(R.string.message_number, AfshIcon.Chat),
    SAVE(com.afsh.commons.R.string.add_number_to_contact, AfshIcon.PersonAdd),
    COPY(com.afsh.commons.R.string.copy, AfshIcon.Copy),
}

/** Declaration order is the overflow menu order (design view 40). */
enum class ThreadMenuAction(@StringRes val label: Int, val icon: AfshIcon) {
    SEARCH(R.string.search_in_conversation, AfshIcon.Search),
    DETAILS(R.string.conversation_details, AfshIcon.Info),
    MUTE(R.string.mute_conversation, AfshIcon.NotificationsOff),
    UNMUTE(R.string.unmute_conversation, AfshIcon.Notifications),
    MARK_UNREAD(R.string.mark_as_unread, AfshIcon.Mail),
    RENAME(R.string.rename_conversation, AfshIcon.Edit),
    ADD_PERSON(R.string.add_person, AfshIcon.PersonAdd),
    ADD_TO_CONTACT(com.afsh.commons.R.string.add_number_to_contact, AfshIcon.PersonAdd),
    COPY_NUMBER(com.afsh.commons.R.string.copy_number_to_clipboard, AfshIcon.Copy),
    LOCK(R.string.lock_chat, AfshIcon.Lock),
    UNLOCK(R.string.unlock_chat, AfshIcon.Unlock),
    ARCHIVE(R.string.archive, AfshIcon.Archive),
    UNARCHIVE(R.string.unarchive, AfshIcon.Inbox),
    /** Opens the Spam and blocking sheet: the sender's filter and Android block live there, not in this menu. */
    SPAM_AND_BLOCKING(R.string.filter_rules, AfshIcon.SpamShield),
    RESTORE(R.string.restore_all_messages, AfshIcon.Restore),
    DELETE(com.afsh.commons.R.string.delete, AfshIcon.Delete),

    ;

    /** Shown in the error color: it removes the conversation. */
    val destructive: Boolean get() = this == DELETE
}

/** Declaration order is the display order; the bar takes the first few (design view 10), the rest overflow. */
enum class MessageAction(@StringRes val label: Int, val icon: AfshIcon) {
    // Leads the bar whenever it shows: only an all-spam selection offers it, and it is why the reader selected.
    NOT_SPAM(R.string.not_spam_short, AfshIcon.Inbox),
    COPY(com.afsh.commons.R.string.copy, AfshIcon.Copy),
    FORWARD(R.string.forward_message, AfshIcon.Forward),

    // Only in a sent message's sheet, for a contact with more than one number.
    OTHER_NUMBER(R.string.send_to_other_number, AfshIcon.Swap),
    REMIND(R.string.remind_me, AfshIcon.Alarm),
    PIN(R.string.pin_message, AfshIcon.Pin),
    UNPIN(R.string.unpin_message, AfshIcon.Unpin),
    STAR(R.string.star_message, AfshIcon.Star),
    UNSTAR(R.string.unstar_message, AfshIcon.StarFilled),
    DELETE(com.afsh.commons.R.string.delete, AfshIcon.Delete),
    SHARE(com.afsh.commons.R.string.share, AfshIcon.Share),
    SELECT_TEXT(com.afsh.commons.R.string.select_text, AfshIcon.TextCursor),
    DETAILS(R.string.message_details, AfshIcon.Info),
    SAVE_AS(com.afsh.commons.R.string.save_as, AfshIcon.Download),
    RESTORE(R.string.restore, AfshIcon.Restore),
    SELECT_ALL(com.afsh.commons.R.string.select_all, AfshIcon.Checklist),

    // Only in a tapped message's sheet: starts selection with that message, as a long press does.
    SELECT(R.string.inbox_select, AfshIcon.Checklist),

    // Only in a scheduled message's sheet (84).
    EDIT_SCHEDULED(R.string.edit_message_and_time, AfshIcon.Edit),
    SEND_NOW(R.string.send_now, AfshIcon.Send),
}

/** Same rules as the old contextual action bar. */
fun selectionActions(state: ThreadUiState): List<MessageAction> {
    val selected = state.selectedMessages
    if (selected.isEmpty()) return emptyList()
    val single = selected.size == 1
    val hasText = selected.any { it.body.isNotEmpty() }
    val allStarred = selected.all { state.isStarred(it) }
    val anyFailed = selected.any { it.type == android.provider.Telephony.Sms.MESSAGE_TYPE_FAILED }
    return MessageAction.entries.filter { action ->
        when (action) {
            MessageAction.COPY -> hasText
            MessageAction.FORWARD -> selected.none { it.isScheduled }
            // 13 is for messages that exist; a scheduled one is edited from its sheet (84).
            MessageAction.DETAILS -> single && !selected.first().isScheduled
            MessageAction.EDIT_SCHEDULED, MessageAction.SEND_NOW, MessageAction.SELECT,
            MessageAction.OTHER_NUMBER, MessageAction.REMIND, MessageAction.PIN, MessageAction.UNPIN -> false
            MessageAction.STAR -> !state.isRecycleBin && !anyFailed && !allStarred
            MessageAction.UNSTAR -> !state.isRecycleBin && !anyFailed && allStarred
            MessageAction.SHARE -> single && hasText && !anyFailed
            MessageAction.SELECT_TEXT -> single && hasText
            MessageAction.SAVE_AS -> selected.any { !it.attachment?.attachments.isNullOrEmpty() }
            MessageAction.NOT_SPAM -> selected.all { state.spamReason(it) != null }
            MessageAction.RESTORE -> state.isRecycleBin
            MessageAction.DELETE, MessageAction.SELECT_ALL -> true
        }
    }
}

/**
 * The sheet a tap on one message opens (R6-48), in sheet order. Message details and Select sit there too, so
 * neither needs a long press first. A scheduled message offers Edit, Send now and Delete instead (84, D05).
 */
fun tapActions(message: Message, state: ThreadUiState): List<MessageAction> {
    if (message.isScheduled) return listOf(MessageAction.EDIT_SCHEDULED, MessageAction.SEND_NOW, MessageAction.DELETE)
    val failed = message.type == android.provider.Telephony.Sms.MESSAGE_TYPE_FAILED
    val hasText = message.body.isNotEmpty()
    val pinned = state.isPinned(message)
    val starred = state.isStarred(message)
    // What marks a message for later is not for one that never went or is in the bin.
    val keeps = !failed && !state.isRecycleBin
    val offered = mapOf(
        MessageAction.COPY to hasText,
        MessageAction.SHARE to (!failed && hasText),
        MessageAction.SELECT_TEXT to message.body.isNotBlank(),
        MessageAction.PIN to (keeps && !pinned),
        MessageAction.UNPIN to (!state.isRecycleBin && pinned),
        MessageAction.REMIND to keeps,
        MessageAction.STAR to (keeps && !starred),
        MessageAction.UNSTAR to (keeps && starred),
        MessageAction.OTHER_NUMBER to
            (!message.isReceivedMessage() && !state.isRecycleBin && state.header.numbers.size > 1),
    )
    return listOf(
        MessageAction.COPY, MessageAction.FORWARD, MessageAction.OTHER_NUMBER,
        MessageAction.STAR, MessageAction.UNSTAR, MessageAction.SHARE,
        MessageAction.PIN, MessageAction.UNPIN, MessageAction.REMIND,
        MessageAction.SELECT_TEXT, MessageAction.DETAILS, MessageAction.SELECT, MessageAction.DELETE,
    ).filter { offered[it] != false }
}

private val BAR_ACTIONS = setOf(MessageAction.NOT_SPAM, MessageAction.COPY, MessageAction.FORWARD, MessageAction.STAR, MessageAction.UNSTAR, MessageAction.DELETE)

fun List<MessageAction>.splitForBar(): Pair<List<MessageAction>, List<MessageAction>> = partition { it in BAR_ACTIONS }
