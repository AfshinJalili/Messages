package com.afsh.messages.activities

import android.content.Intent
import com.afsh.commons.extensions.copyToClipboard
import com.afsh.commons.extensions.isSameNumber
import com.afsh.commons.extensions.launchActivityIntent
import com.afsh.commons.helpers.KEY_PHONE
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.dialNumber
import com.afsh.messages.extensions.getAddresses
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.helpers.ContactNumbers
import com.afsh.messages.models.Message
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.SheetOption
import com.afsh.messages.ui.components.dayLabel
import com.afsh.messages.ui.components.pick
import com.afsh.messages.ui.ltr
import com.afsh.messages.ui.thread.NumberAction
import com.afsh.messages.ui.thread.NumberOption

/**
 * A contact's other numbers. Each number keeps a conversation of its own, so where a message goes is never in
 * doubt; this names the one on screen and moves to another, with the text being written.
 */
internal class ThreadNumbers(private val visit: ThreadVisit) {
    private val activity get() = visit.activity

    /** The contact's numbers when it has more than one; read off the main thread by [read]. */
    @Volatile
    var options: List<NumberOption> = emptyList()
        private set

    val currentLabel: String? get() = options.firstOrNull { it.current }?.label

    /** Blocking. */
    fun read() {
        val current = visit.people.participants.getAddresses().singleOrNull() ?: return
        val contacts = ContactNumbers.of(activity)
        val siblings = contacts.ofSameContact(current)
        if (siblings.isEmpty()) {
            options = emptyList()
            return
        }
        val conversations = activity.conversationsDB.getAll().filterNot { it.isGroupConversation }
        options = siblings.map { sibling ->
            val last = conversations.firstOrNull { it.phoneNumber.isSameNumber(sibling.number) && !it.isScheduled }
            NumberOption(
                number = sibling.number,
                label = contacts.label(sibling.number).orEmpty(),
                lastMessage = last?.let { dayLabel(activity, (it.previewDate ?: it.date) * MILLIS) },
                current = sibling.number.isSameNumber(current),
            )
        }
    }

    /** The same contact's conversation on [number], with the text and attachments being written here. */
    fun switchTo(number: String) {
        val holder = visit.holder
        val text = holder.text
        val attachments = holder.attachments.map { it.id }
        // Clear the old composer only once the target thread id resolves and the switch commits.
        open(number, text, attachments, clearPrevious = true)
    }

    /**
     * Writes sent [message] again to another of the contact's numbers. It waits in the composer: Send stays the
     * person's.
     */
    fun sendToOther(message: Message) {
        val others = options.filterNot { it.current }
        val attachments = message.attachment?.attachments.orEmpty().map { it.uriString }
        if (others.size == 1) {
            open(others.single().number, message.body, attachments)
            return
        }
        activity.pick(
            title = activity.getString(R.string.send_to_other_number),
            options = others.map { SheetOption(it.number, it.label, AfshIcon.Swap, ltr(it.number)) },
        ) { open(it, message.body, attachments) }
    }

    /** A phone number tapped in a message. */
    fun act(number: String, action: NumberAction) {
        when (action) {
            NumberAction.CALL -> activity.dialNumber(number)
            NumberAction.MESSAGE -> open(number, text = "", attachments = emptyList(), title = number)
            NumberAction.SAVE -> activity.launchActivityIntent(
                Intent(Intent.ACTION_INSERT_OR_EDIT)
                    .setType("vnd.android.cursor.item/contact")
                    .putExtra(KEY_PHONE, number),
            )
            NumberAction.COPY -> activity.copyToClipboard(number)
        }
    }

    private fun open(
        number: String,
        text: String,
        attachments: List<String>,
        title: String = visit.holder.ui.header.title,
        clearPrevious: Boolean = false,
    ) {
        val app = activity.applicationContext
        ensureBackgroundThread {
            val threadId = app.getThreadId(setOf(number))
            activity.runOnUiThread {
                if (!visit.isCurrent() || activity.isDestroyed || activity.isFinishing) return@runOnUiThread
                if (clearPrevious && threadId == visit.threadId) return@runOnUiThread
                activity.openNumber(threadId, title, number, text, attachments, clearPrevious = clearPrevious)
            }
        }
    }

    private companion object {
        const val MILLIS = 1000L
    }
}
