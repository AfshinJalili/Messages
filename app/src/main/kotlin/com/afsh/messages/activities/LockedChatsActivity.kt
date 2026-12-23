package com.afsh.messages.activities

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.afsh.commons.extensions.toast
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.App
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.DraftsRepository
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.helpers.affectsConversationList
import com.afsh.messages.helpers.deleteConversation
import com.afsh.messages.helpers.numberLabel
import com.afsh.messages.helpers.sortedForInbox
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.components.confirm
import com.afsh.messages.ui.inbox.InboxRow
import com.afsh.messages.ui.library.LockedChatsEvent
import com.afsh.messages.ui.library.LockedChatsScreen
import com.afsh.messages.ui.library.LockedChatsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The conversations behind the chat lock's code. The code is asked for first, unless it was just given in the
 * inbox's search. Also stands in front of a locked conversation opened from elsewhere, such as a notification: then it
 * only asks for the code ([unlockIntent]).
 */
class LockedChatsActivity : ComposePageActivity() {
    private val chatLock by lazy { ChatLock.from(this) }
    private val onlyAsks by lazy { intent.getBooleanExtra(ONLY_ASKS, false) }
    private val actions = LockedChatActions(this, onChanged = ::changed, onDelete = ::confirmDelete)
    private var state by mutableStateOf(LockedChatsUiState(open = ChatLock.open, loading = true))

    /** The phone's own lock stands in for a forgotten code. */
    private val phoneLock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) askNewCode(this, chatLock) { opened() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reloadOnMessagingEvents { it.affectsConversationList() }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Going back to the inbox locks them again.
        if (isFinishing && !onlyAsks) ChatLock.open = false
    }

    @Composable
    override fun Page() = LockedChatsScreen(state, ::onEvent, snackbarHostState = snackbarHost)

    private fun onEvent(event: LockedChatsEvent) {
        when (event) {
            LockedChatsEvent.Back -> finish()
            is LockedChatsEvent.Enter -> lifecycleScope.launch {
                if (withContext(Dispatchers.Default) { chatLock.matches(event.code) }) {
                    opened()
                } else {
                    state = state.copy(wrongCode = true)
                }
            }
            LockedChatsEvent.Forgot -> forgot()
            LockedChatsEvent.ChangeCode -> askNewCode(this, chatLock) { toast(R.string.chat_code_changed) }
            is LockedChatsEvent.Open -> startActivity(
                Intent(this, ThreadActivity::class.java)
                    .putExtra(THREAD_ID, event.row.threadId)
                    .putExtra(THREAD_TITLE, event.row.conversation.title)
                    .putExtra(ThreadActivity.FROM_LOCKED_CHATS, true),
            )
            is LockedChatsEvent.ToggleSelection -> {
                val id = event.row.threadId
                state = state.copy(selected = if (id in state.selected) state.selected - id else state.selected + id)
            }
            LockedChatsEvent.SelectAll -> state = state.copy(selected = state.rows.mapTo(HashSet()) { it.threadId })
            LockedChatsEvent.ClearSelection -> state = state.copy(selected = emptySet())
            is LockedChatsEvent.Act -> actions.run(event.action, state.selectedRows.map { it.conversation })
        }
    }

    private fun changed() {
        state = state.copy(selected = emptySet())
        reload()
    }

    /** For good: the Recycle Bin would show what was locked. */
    private fun confirmDelete(chats: List<Conversation>) = confirm(
        title = resources.getQuantityString(R.plurals.delete_conversations_title, chats.size, chats.size),
        explanation = resources.getQuantityString(R.plurals.delete_conversations_forever_text, chats.size),
        confirmLabel = getString(R.string.delete_forever),
        destructive = true,
    ) {
        state = state.copy(selected = emptySet())
        deleteConversationsWithUndo(chats.map { it.threadId }) { deleteConversation(it, toRecycleBin = false) }
    }

    private fun opened() {
        ChatLock.open = true
        if (onlyAsks) {
            setResult(RESULT_OK)
            finish()
        } else {
            (application as App).hidePreviewInRecents(this)
            reload()
        }
    }

    @Suppress("DEPRECATION")
    private fun forgot() {
        val prompt = getSystemService(KeyguardManager::class.java)
            ?.createConfirmDeviceCredentialIntent(
                getString(R.string.chat_code_forgot),
                getString(R.string.chat_code_forgot_text),
            )
        if (prompt != null) phoneLock.launch(prompt) else toast(R.string.chat_code_no_phone_lock)
    }

    override fun reload() {
        if (!ChatLock.open) {
            state = state.copy(open = false, rows = emptyList(), selected = emptySet())
            return
        }
        ensureBackgroundThread {
            val rows = lockedRows()
            val ids = rows.mapTo(HashSet()) { it.threadId }
            runOnUiThread {
                state = LockedChatsUiState(open = true, rows = rows, selected = state.selected intersect ids)
            }
        }
    }

    /** The locked chats as the inbox would list them, with its previews; those with only spam have none. */
    private fun lockedRows(): List<InboxRow> {
        val shown = chatLock.threads - UndoDeletion.threads
        val previewed = (conversationsDB.getNonArchived() + conversationsDB.getAllArchived())
            .associateBy { it.threadId }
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

    companion object {
        private const val ONLY_ASKS = "only_asks"

        /** The locked list, behind its code. */
        fun intent(context: Context): Intent = Intent(context, LockedChatsActivity::class.java)

        /** Only asks for the code, for the conversation underneath: RESULT_OK once it is given. */
        fun unlockIntent(context: Context): Intent = intent(context).putExtra(ONLY_ASKS, true)
    }
}
