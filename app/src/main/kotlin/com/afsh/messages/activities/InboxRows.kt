package com.afsh.messages.activities

import com.afsh.messages.helpers.Config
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
