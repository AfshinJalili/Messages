package com.afsh.messages.helpers

import android.content.Context
import android.content.Intent
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.getAddresses
import com.afsh.messages.extensions.getThreadParticipants
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.extensions.removeDiacriticsIfNeeded
import com.afsh.messages.messaging.sendMessageCompat
import com.afsh.messages.models.Message

private const val FORWARDED_IDS = "forwarded_ids"
private const val FORWARDED_ARE_MMS = "forwarded_are_mms"

/** The messages this intent asks to send on, in the order they go. */
fun Intent.putForwarded(messages: List<MessageRef>): Intent =
    putExtra(FORWARDED_IDS, messages.map { it.id }.toLongArray())
        .putExtra(FORWARDED_ARE_MMS, messages.map { it.isMms }.toBooleanArray())

fun Intent.forwarded(): List<MessageRef> {
    val ids = getLongArrayExtra(FORWARDED_IDS) ?: return emptyList()
    val areMms = getBooleanArrayExtra(FORWARDED_ARE_MMS) ?: return emptyList()
    return ids.toList().zip(areMms.toList()) { id, isMms -> MessageRef(id, isMms, date = 0) }
}

fun Intent.removeForwarded() {
    removeExtra(FORWARDED_IDS)
    removeExtra(FORWARDED_ARE_MMS)
}

/** Blocking. The messages [refs] name, in that order; one deleted meanwhile is left out. */
fun Context.loadForwarded(refs: List<MessageRef>): List<Message> {
    val found = TelephonyReader(this).getMessages(refs).associateBy { messageSearchKey(it.id, it.isMMS) }
    return refs.mapNotNull { found[it.key] }
}

/** How many provider rows sending these takes: every attachment goes as an MMS of its own. */
fun List<Message>.sentParts(): Int = sumOf { maxOf(1, it.attachment?.attachments.orEmpty().size) }

/**
 * Blocking. Sends a copy of each of [messages], in order, to conversation [threadId], on the SIM that conversation
 * uses. For a conversation that is not on screen; the open one sends through [MessageSendCoordinator.forward].
 */
fun Context.forwardTo(threadId: Long, messages: List<Message>) {
    val recipients = getThreadParticipants(threadId, null).getAddresses()
    if (recipients.isEmpty() || messages.isEmpty()) return
    val subscriptionId = backgroundSubscriptionId(threadId, recipients)
    messages.forEach { message ->
        val body = message.body.removeDiacriticsIfNeeded(config.useSimpleCharacters)
        sendMessageCompat(body, recipients, subscriptionId, message.attachment?.attachments.orEmpty())
    }
    val sent = TelephonyReader(this)
        .getMessages(threadId, includeScheduledMessages = false, limit = messages.sentParts())
        .filterNot { it.isReceivedMessage() }
    messagesDB.insertMessages(sent)
    ConversationRepository.from(this).refreshFromTelephony(listOf(threadId))
    MessagingEvents.publish(MessagingEvent.ConversationsChanged(threadId = threadId, reconcile = true))
}
