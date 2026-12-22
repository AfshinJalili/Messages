package com.afsh.messages.activities

import androidx.lifecycle.lifecycleScope
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.helpers.MessageRef
import com.afsh.messages.helpers.forwarded
import com.afsh.messages.helpers.loadForwarded
import com.afsh.messages.helpers.numberLabel
import com.afsh.messages.helpers.removeForwarded
import com.afsh.messages.models.Message
import com.afsh.messages.ui.components.confirm
import com.afsh.messages.ui.inbox.titleWithNumber
import com.afsh.messages.ui.isolate
import kotlinx.coroutines.launch

private const val PREVIEWED_MESSAGES = 3
private const val PREVIEW_LENGTH = 80

/** Chooses where [messages] go; what was sent from there is said here. */
internal fun ThreadVisit.forward(messages: List<Message>) {
    holder.clearSelection()
    activity.forward.launch(messages.map { MessageRef(it.id, it.isMMS, it.date) })
}

/** [count] conversations got the messages chosen here. */
internal fun ThreadActivity.sayForwarded(count: Int) {
    lifecycleScope.launch {
        snackbarHost.showSnackbar(resources.getQuantityString(R.plurals.forwarded_to_chats, count, count))
    }
}

/**
 * This conversation was opened to send messages on to: asks first, naming it, then sends each as a message of its
 * own. The composer is left out of it. The question comes back after a rotation, until it is answered.
 */
internal fun ThreadVisit.askToForward() {
    val refs = activity.intent.forwarded()
    if (refs.isEmpty()) return
    val title = holder.ui.header.title
    ensureBackgroundThread {
        val copies = activity.loadForwarded(refs)
        // Which of a contact's numbers this is, as the inbox tells their conversations apart.
        val number = people.addresses.singleOrNull()
        val name = titleWithNumber(title, number?.let { activity.numberLabel(threadId, it) })
        activity.runOnUiThread {
            if (copies.isEmpty() || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            activity.confirm(
                title = activity.getString(R.string.forward_question, isolate(name)),
                explanation = activity.forwardedPreview(copies),
                confirmLabel = activity.getString(R.string.send_message),
                onDismissed = { activity.intent.removeForwarded() },
            ) {
                activity.intent.removeForwarded()
                sender.forward(copies, holder.sendSubscriptionId)
                holder.scrollToBottom()
            }
        }
    }
}

/** The first lines of what goes, one message a line, and how many more there are. */
internal fun SimpleActivity.forwardedPreview(messages: List<Message>): String {
    val lines = messages.take(PREVIEWED_MESSAGES).map { message ->
        val text = message.body.ifBlank { message.attachment?.attachments?.firstOrNull()?.filename.orEmpty() }
        val line = text.replace('\n', ' ')
        val bullet = if (messages.size > 1) "• " else ""
        bullet + isolate(if (line.length > PREVIEW_LENGTH) line.take(PREVIEW_LENGTH).trimEnd() + "…" else line)
    }
    val left = messages.size - lines.size
    val more = if (left > 0) resources.getQuantityString(R.plurals.forward_more, left, left) else null
    return (lines + listOfNotNull(more)).joinToString("\n")
}
