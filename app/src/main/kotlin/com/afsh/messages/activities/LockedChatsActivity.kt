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
import com.afsh.messages.R
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.helpers.affectsConversationList
import com.afsh.messages.ui.inbox.InboxRow
import com.afsh.messages.ui.library.LockedChatsEvent
import com.afsh.messages.ui.library.LockedChatsScreen
import com.afsh.messages.ui.library.LockedChatsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The conversations behind the chat lock's code. The code is asked for first, unless it was just given in the
 * inbox's search. Also stands in front of a locked conversation opened from elsewhere, such as a notification.
 */
class LockedChatsActivity : ComposePageActivity() {
    private val chatLock by lazy { ChatLock.from(this) }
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
        if (isFinishing) ChatLock.open = false
    }

    @Composable
    override fun Page() = LockedChatsScreen(state, ::onEvent)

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
            is LockedChatsEvent.Open -> open(event.row.threadId, event.row.conversation.title)
        }
    }

    private fun opened() {
        ChatLock.open = true
        val wanted = intent.getLongExtra(THREAD_ID, 0)
        intent.removeExtra(THREAD_ID)
        if (wanted != 0L) open(wanted, title = null)
        reload()
    }

    private fun open(threadId: Long, title: String?) {
        startActivity(
            Intent(this, ThreadActivity::class.java)
                .putExtra(THREAD_ID, threadId)
                .putExtra(THREAD_TITLE, title.orEmpty()),
        )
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
            state = state.copy(open = false, rows = emptyList())
            return
        }
        ensureBackgroundThread {
            val locked = chatLock.threads
            val rows = conversationsDB.getAll().filter { it.threadId in locked }.sortedByDescending { it.date }
                .map { InboxRow(it, draft = null, pinned = false, muted = false) }
            runOnUiThread { state = LockedChatsUiState(open = true, rows = rows) }
        }
    }

    companion object {
        /** The locked list; [threadId] opens that conversation once the code is given. */
        fun intent(context: Context, threadId: Long = 0): Intent =
            Intent(context, LockedChatsActivity::class.java).putExtra(THREAD_ID, threadId)
    }
}
