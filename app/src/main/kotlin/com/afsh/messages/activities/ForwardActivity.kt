package com.afsh.messages.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.afsh.commons.extensions.getBlockedNumbers
import com.afsh.commons.extensions.hideKeyboard
import com.afsh.commons.extensions.isNumberBlocked
import com.afsh.commons.extensions.showErrorToast
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.ContactNumbers
import com.afsh.messages.helpers.MessageRef
import com.afsh.messages.helpers.SearchQuery
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_NUMBER
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.helpers.forwardTo
import com.afsh.messages.helpers.forwarded
import com.afsh.messages.helpers.loadForwarded
import com.afsh.messages.helpers.putForwarded
import com.afsh.messages.helpers.readContactNumbers
import com.afsh.messages.helpers.sortedForInbox
import com.afsh.messages.messaging.isShortCodeWithLetters
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.Message
import com.afsh.messages.ui.components.confirm
import com.afsh.messages.ui.forward.ForwardEvent
import com.afsh.messages.ui.forward.ForwardScreen
import com.afsh.messages.ui.forward.ForwardTargets
import com.afsh.messages.ui.forward.ForwardUiState
import com.afsh.messages.ui.inbox.InboxRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where to send messages on to: the conversations as the inbox lists them, with a search over them and the contacts.
 * A tap opens that conversation, which asks and sends; several chosen here are asked about and sent from here.
 */
class ForwardActivity : ComposePageActivity() {
    private var state by mutableStateOf(ForwardUiState())
    private var targets: ForwardTargets? = null
    private var search: Job? = null
    private var sending = false
    private val messages: List<MessageRef> by lazy { intent.forwarded() }

    @Composable
    override fun Page() = ForwardScreen(state, ::onEvent)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureBackgroundThread {
            val loaded = loadTargets()
            runOnUiThread {
                targets = loaded
                show(state.query)
            }
        }
    }

    /** Everyone a message can go to: not a locked chat, nor a sender that takes no replies or is blocked. */
    private fun loadTargets(): ForwardTargets {
        val hidden = UndoDeletion.threads + ChatLock.from(this).threads
        val blocked = getBlockedNumbers()
        val pinned = config.pinnedConversations
        fun takesMessages(number: String) = !isShortCodeWithLetters(number) && !isNumberBlocked(number, blocked)
        val conversations = conversationsDB.getSearchablePeople()
            .map { it.toConversation() }
            .filterNot { it.threadId in hidden || it.isScheduled }
            .filter { it.isGroupConversation || takesMessages(it.phoneNumber) }
        val book = readContactNumbers()
        val labels = ContactNumbers(book).labelsToTellApart(
            conversations.filterNot { it.isGroupConversation }.associate { it.threadId to it.phoneNumber },
        )
        val rows = ArrayList(conversations).sortedForInbox(pinned).map { it.toRow(pinned, labels[it.threadId]) }
        return ForwardTargets(rows, book.filterNot { isNumberBlocked(it.number, blocked) })
    }

    private fun Conversation.toRow(pinned: Set<String>, label: String?) = InboxRow(
        conversation = this,
        draft = null,
        pinned = threadId.toString() in pinned,
        muted = config.isConversationMuted(threadId),
        numberLabel = label,
    )

    private fun show(query: String) {
        state = state.copy(query = query)
        val all = targets ?: return
        search?.cancel()
        search = lifecycleScope.launch {
            val found = withContext(Dispatchers.Default) { all.find(SearchQuery(query), query) }
            state = state.copy(loading = false, chats = found.chats, contacts = found.contacts)
        }
    }

    private fun onEvent(event: ForwardEvent) {
        when (event) {
            ForwardEvent.Back -> finish()
            is ForwardEvent.Search -> show(event.query)
            is ForwardEvent.Open -> open(event.row)
            is ForwardEvent.Toggle -> state = state.toggled(event.row)
            ForwardEvent.ChooseSeveral -> state = state.copy(choosing = true)
            ForwardEvent.StopChoosing -> state = state.copy(choosing = false, chosen = emptyList())
            ForwardEvent.SendToChosen -> askToSend(state.chosen)
        }
    }

    /** The conversation takes over: it shows who this is, asks, and sends. */
    private fun open(row: InboxRow) {
        hideKeyboard()
        ensureBackgroundThread {
            val threadId = threadOf(row)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val chat = row.conversation
                startActivity(
                    Intent(this, ThreadActivity::class.java)
                        .putExtra(THREAD_ID, threadId)
                        .putExtra(THREAD_TITLE, chat.title)
                        .apply { if (!chat.isGroupConversation) putExtra(THREAD_NUMBER, chat.phoneNumber) }
                        .putForwarded(messages),
                )
                finish()
            }
        }
    }

    private fun askToSend(chosen: List<InboxRow>) {
        if (chosen.isEmpty() || sending) return
        ensureBackgroundThread {
            val copies = loadForwarded(messages)
            runOnUiThread {
                if (isFinishing || isDestroyed || sending) return@runOnUiThread
                confirm(
                    title = resources.getQuantityString(R.plurals.forward_to_chats_question, chosen.size, chosen.size),
                    explanation = forwardedPreview(copies),
                    confirmLabel = getString(R.string.send_message),
                ) { sendToChosen(chosen, copies) }
            }
        }
    }

    private fun sendToChosen(chosen: List<InboxRow>, copies: List<Message>) {
        if (sending) return
        sending = true
        val app = applicationContext
        ensureBackgroundThread {
            var sentCount = 0
            var firstError: Exception? = null
            chosen.forEach { row ->
                try {
                    val threadId = if (row.threadId > 0) {
                        row.threadId
                    } else {
                        app.getThreadId(setOf(row.conversation.phoneNumber))
                    }
                    app.forwardTo(threadId, copies)
                    sentCount++
                } catch (
                    @Suppress("TooGenericExceptionCaught")
                    e: Exception,
                ) {
                    // Isolate one target failure so remaining forwarded chats still go through.
                    if (firstError == null) firstError = e
                }
            }
            runOnUiThread {
                sending = false
                firstError?.let { app.showErrorToast(it) }
                if (sentCount > 0) setResult(RESULT_OK, Intent().putExtra(EXTRA_SENT_TO, sentCount))
                if (!isDestroyed && !isFinishing) finish()
            }
        }
    }

    /** Blocking. A contact found by search has no conversation until something is sent. */
    private fun threadOf(row: InboxRow): Long =
        if (row.threadId > 0) row.threadId else getThreadId(setOf(row.conversation.phoneNumber))

    /** Takes the messages to send on; gives how many conversations got them, or null when none was sent from here. */
    class Contract : ActivityResultContract<List<MessageRef>, Int?>() {
        override fun createIntent(context: Context, input: List<MessageRef>): Intent =
            Intent(context, ForwardActivity::class.java).putForwarded(input)

        override fun parseResult(resultCode: Int, intent: Intent?): Int? =
            intent?.getIntExtra(EXTRA_SENT_TO, 0)?.takeIf { resultCode == Activity.RESULT_OK && it > 0 }
    }

    private companion object {
        const val EXTRA_SENT_TO = "sent_to"
    }
}
