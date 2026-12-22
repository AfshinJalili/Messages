package com.afsh.messages.helpers

import kotlinx.serialization.Serializable

/** The message kept at the top of a conversation. Its text is kept too: the message may be pages away. */
@Serializable
data class PinnedMessage(val threadId: Long, val messageId: Long, val isMms: Boolean, val text: String)

private const val PINNED_MESSAGES = "pinned_messages"

fun Config.pinnedMessage(threadId: Long): PinnedMessage? =
    storedList(PINNED_MESSAGES, PinnedMessage.serializer()).firstOrNull { it.threadId == threadId }

/** Pins [message] in its conversation, in place of the one there. */
fun Config.pinMessage(message: PinnedMessage) =
    storeList(PINNED_MESSAGES, PinnedMessage.serializer(), othersPinned(message.threadId) + message)

fun Config.unpinMessage(threadId: Long) = storeList(PINNED_MESSAGES, PinnedMessage.serializer(), othersPinned(threadId))

private fun Config.othersPinned(threadId: Long) =
    storedList(PINNED_MESSAGES, PinnedMessage.serializer()).filterNot { it.threadId == threadId }
