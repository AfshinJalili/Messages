package com.afsh.messages.activities

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.commons.extensions.notificationManager
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.helpers.affectsConversationList
import com.afsh.messages.helpers.deleteConversation
import com.afsh.messages.helpers.sortedForInbox
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.components.ConfirmationDialog
import com.afsh.messages.ui.components.TopDestination
import com.afsh.messages.ui.inbox.InboxRow
import com.afsh.messages.ui.library.ArchiveEvent
import com.afsh.messages.ui.library.ArchiveScreen
import com.afsh.messages.ui.library.ArchiveUiState

/**
 * 19 · Archive. Unarchiving hides the rows at once and writes the provider only when its Undo
 * window closes, because that write cannot be reversed. Deleting goes through [UndoDeletion].
 */
class ArchivedConversationsActivity : ComposePageActivity() {
    private var state by mutableStateOf(ArchiveUiState())
    private var archived: List<Conversation> = emptyList()
    private val unarchiving = mutableSetOf<Long>()
    private val conversationRepository by lazy { ConversationRepository.from(this) }
    private var confirm by mutableStateOf<DeleteRequest?>(null)

    /** A deletion waiting for its confirmation dialog. */
    private class DeleteRequest(val conversations: List<Conversation>, val all: Boolean, val toRecycleBin: Boolean)

    @Composable
    override fun Page() {
        ArchiveScreen(state, libraryNavigation(), snackbarHost, ::onEvent)
        confirm?.let { request ->
            val count = request.conversations.size
            ConfirmationDialog(
                title = if (request.all) {
                    stringResource(R.string.empty_archive)
                } else {
                    pluralStringResource(R.plurals.delete_conversations, count, count)
                },
                explanation = when {
                    request.toRecycleBin -> pluralStringResource(R.plurals.delete_conversations_to_bin_text, count)
                    request.all -> stringResource(R.string.empty_archive_confirmation)
                    else -> stringResource(R.string.delete_forever_conversation_text)
                },
                confirmLabel = stringResource(com.afsh.commons.R.string.delete),
                dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
                onConfirm = {
                    confirm = null
                    delete(request)
                },
                onDismiss = { confirm = null },
                destructive = !request.toRecycleBin,
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reloadOnMessagingEvents { it.affectsConversationList() }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun reload() {
        ensureBackgroundThread {
            val conversations = runCatching { conversationsDB.getAllArchived() }.getOrDefault(emptyList())
            runOnUiThread {
                archived = conversations
                publish()
            }
        }
    }

    private fun publish() {
        val hidden = UndoDeletion.threads + unarchiving + ChatLock.from(this).threads
        val pinned = config.pinnedConversations
        val rows = ArrayList(archived.filter { it.threadId !in hidden }).sortedForInbox(pinned).map {
            InboxRow(
                conversation = it,
                draft = null,
                pinned = it.threadId.toString() in pinned,
                muted = config.isConversationMuted(it.threadId),
            )
        }
        val visible = rows.map { it.threadId }.toSet()
        state = ArchiveUiState(loading = false, rows = rows, selected = state.selected intersect visible)
    }

    private fun onEvent(event: ArchiveEvent) {
        when (event) {
            ArchiveEvent.Back -> finish()
            ArchiveEvent.BackToInbox -> {
                startActivity(MainActivity.topLevelIntent(this, TopDestination.INBOX))
                finish()
            }
            is ArchiveEvent.Open -> openConversation(event.row.conversation)
            is ArchiveEvent.ToggleSelection -> toggle(event.row.threadId)
            ArchiveEvent.SelectAll -> state = state.copy(selected = state.rows.map { it.threadId }.toSet())
            ArchiveEvent.ClearSelection -> state = state.copy(selected = emptySet())
            is ArchiveEvent.Unarchive -> unarchive(event.conversations)
            is ArchiveEvent.Delete -> confirm = DeleteRequest(
                event.conversations,
                all = false,
                toRecycleBin = config.useRecycleBin,
            )
            ArchiveEvent.DeleteAll -> confirm = DeleteRequest(
                state.rows.map { it.conversation },
                all = true,
                toRecycleBin = config.useRecycleBin,
            )
        }
    }

    override fun onBackPressedCompat(): Boolean {
        if (state.selecting) {
            state = state.copy(selected = emptySet())
            return true
        }
        return super.onBackPressedCompat()
    }

    private fun toggle(threadId: Long) {
        val selected = state.selected
        state = state.copy(selected = if (threadId in selected) selected - threadId else selected + threadId)
    }

    private fun unarchive(conversations: List<Conversation>) {
        val ids = conversations.map { it.threadId }.toSet() - unarchiving
        if (ids.isEmpty()) return
        unarchiving += ids
        state = state.copy(selected = emptySet())
        publish()
        offerUndo(
            message = resources.getQuantityString(R.plurals.conversations_unarchived, ids.size, ids.size),
            onUndo = {
                unarchiving -= ids
                publish()
            },
            onTimeout = {
                ensureBackgroundThread {
                    ids.forEach { conversationRepository.setArchived(it, false) }
                    runOnUiThread {
                        unarchiving -= ids
                        reload()
                        MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
                    }
                }
            },
        )
    }

    private fun delete(request: DeleteRequest) {
        state = state.copy(selected = emptySet())
        deleteConversationsWithUndo(request.conversations.map { it.threadId }) { threadId ->
            deleteConversation(threadId, request.toRecycleBin)
            notificationManager.cancel(threadId.hashCode())
        }
    }

    private fun openConversation(conversation: Conversation) {
        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, conversation.threadId)
            putExtra(THREAD_TITLE, conversation.title)
            startActivity(this)
        }
    }
}
