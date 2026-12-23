package com.afsh.messages.activities

import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.components.chooseMute
import com.afsh.messages.ui.inbox.InboxAction

/**
 * What the list of locked chats does with the selected ones. [onChanged] runs on the main thread once they have
 * changed; [onDelete] asks first.
 */
internal class LockedChatActions(
    private val activity: SimpleActivity,
    private val onChanged: () -> Unit,
    private val onDelete: (List<Conversation>) -> Unit,
) {
    fun run(action: InboxAction, chats: List<Conversation>) {
        val conversations = ConversationRepository.from(activity)
        when (action) {
            InboxAction.MARK_READ -> change { chats.forEach { conversations.markThreadRead(it.threadId) } }
            InboxAction.MARK_UNREAD -> change { chats.forEach { conversations.markThreadUnread(it.threadId) } }
            InboxAction.MUTE -> activity.chooseMute { until -> change { mute(chats, muted = true, until) } }
            InboxAction.UNMUTE -> change { mute(chats, muted = false) }
            InboxAction.PIN -> change { activity.config.addPinnedConversations(chats) }
            InboxAction.UNPIN -> change { activity.config.removePinnedConversations(chats) }
            InboxAction.DELETE -> onDelete(chats)
            else -> Unit
        }
    }

    private fun mute(chats: List<Conversation>, muted: Boolean, until: Long? = null) =
        chats.forEach { activity.config.setConversationMuted(it.threadId, muted, until) }

    private fun change(work: () -> Unit) = ensureBackgroundThread {
        work()
        activity.runOnUiThread(onChanged)
    }
}
