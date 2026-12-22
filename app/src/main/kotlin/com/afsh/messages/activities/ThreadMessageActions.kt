package com.afsh.messages.activities

import com.afsh.commons.extensions.launchViewIntent
import com.afsh.messages.helpers.RecycleBinRepository
import com.afsh.messages.helpers.ScamCheck
import com.afsh.messages.helpers.formatDate
import android.content.Intent
import com.afsh.commons.extensions.copyToClipboard
import com.afsh.commons.extensions.getTimeFormat
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.models.Message
import com.afsh.messages.ui.components.confirm
import com.afsh.messages.ui.ltr

/** One message copies as-is; several copy as a dated transcript. */
internal fun SimpleActivity.copyMessages(messages: List<Message>) {
    val text = if (messages.size == 1) {
        messages.first().body
    } else {
        val format = "${config.dateFormat}, ${getTimeFormat()}"
        messages.filter { it.body.isNotEmpty() }.joinToString("\n\n") { message ->
            val sender = if (message.isReceivedMessage()) message.senderName else getString(R.string.me)
            "[${formatDate(format, message.millis(), config.calendarSystem)}] $sender: ${message.body}"
        }
    }
    if (text.isNotEmpty()) copyToClipboard(text)
}

/**
 * Deleting messages confirms (D03), as 82 does for conversations: into the recycle bin when it is
 * on, otherwise for good. Delete forever is in the recycle bin, not here.
 */
internal fun SimpleActivity.confirmDeleteMessages(
    messages: List<Message>,
    isRecycleBin: Boolean,
    delete: (messages: List<Message>, toRecycleBin: Boolean) -> Unit,
) {
    val count = messages.size
    val toRecycleBin = !isRecycleBin && messages.all { RecycleBinRepository.takes(this, it.threadId) }
    confirm(
        title = resources.getQuantityString(R.plurals.delete_messages_title, count, count),
        explanation = resources.getQuantityString(
            if (toRecycleBin) R.plurals.delete_messages_to_bin_text else R.plurals.delete_messages_forever_text,
            count,
        ),
        confirmLabel = getString(if (toRecycleBin) com.afsh.commons.R.string.delete else R.string.delete_forever),
        destructive = !toRecycleBin,
    ) {
        ensureBackgroundThread { delete(messages, toRecycleBin) }
    }
}

internal fun SimpleActivity.confirmRestoreMessages(messages: List<Message>, restore: (List<Message>) -> Unit) {
    val count = messages.size
    confirm(
        title = resources.getQuantityString(R.plurals.restore_messages_title, count, count),
        explanation = resources.getQuantityString(R.plurals.restore_messages_text, count),
        confirmLabel = getString(R.string.restore),
    ) {
        ensureBackgroundThread { restore(messages) }
    }
}

/** Every chosen message's text, oldest first, with all their attachments, in one message to someone else. */
internal fun SimpleActivity.forwardMessages(messages: List<Message>) {
    val attachments = messages.flatMap { it.attachment?.attachments.orEmpty() }.mapTo(ArrayList()) { it.getUri() }
    Intent(this, NewConversationActivity::class.java).apply {
        action = if (attachments.isEmpty()) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE
        putExtra(Intent.EXTRA_TEXT, messages.map { it.body }.filter { it.isNotEmpty() }.joinToString("\n\n"))
        if (attachments.isNotEmpty()) putExtra(Intent.EXTRA_STREAM, attachments)
        startActivity(this)
    }
}

/** Asks before a doubtful [url] opens, naming the site it really goes to. */
internal fun SimpleActivity.askToOpen(url: String) = confirm(
    title = getString(R.string.risky_link_title),
    explanation = getString(R.string.risky_link_text, ltr(ScamCheck.hostOf(url) ?: url)),
    confirmLabel = getString(R.string.open_anyway),
    destructive = true,
) { launchViewIntent(url) }
