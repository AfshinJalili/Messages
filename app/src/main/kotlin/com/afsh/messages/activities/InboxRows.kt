package com.afsh.messages.activities

import android.content.Context
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.Config
import com.afsh.messages.helpers.DraftsRepository
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.helpers.numberLabel
import com.afsh.messages.helpers.sortedForInbox
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.inbox.InboxRow

/** [this] as the lists of conversations show it, with what [config] keeps about it. */
internal fun Conversation.toInboxRow(config: Config, draft: String? = null, numberLabel: String? = null) = InboxRow(
    conversation = this,
    draft = draft,
    pinned = threadId.toString() in config.pinnedConversations,
    muted = config.isConversationMuted(threadId),
    numberLabel = numberLabel,
    snoozed = config.mutedUntil(threadId) != null,
)

/** Blocking. The locked chats as the inbox would list them, with its previews; those with only spam have none. */
internal fun Context.lockedChatRows(): List<InboxRow> {
    val shown = ChatLock.from(this).threads - UndoDeletion.threads
    val previewed = (conversationsDB.getNonArchived() + conversationsDB.getAllArchived()).associateBy { it.threadId }
    val drafts = DraftsRepository.from(this).getAll()
    return conversationsDB.getAll()
        .filter { it.threadId in shown }
        .map { previewed[it.threadId] ?: it }
        .sortedForInbox(config.pinnedConversations)
        .map { chat ->
            val label = if (chat.isGroupConversation) null else numberLabel(chat.threadId, chat.phoneNumber)
            chat.toInboxRow(config, drafts[chat.threadId], label)
        }
}
