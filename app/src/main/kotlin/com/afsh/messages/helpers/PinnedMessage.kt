package com.afsh.messages.helpers

import com.afsh.messages.models.Message
import kotlinx.serialization.Serializable

/** A message kept within reach at the top of its conversation. Its text is kept too: it may be pages away. */
@Serializable
data class PinnedMessage(
    val threadId: Long,
    val messageId: Long,
    val isMms: Boolean,
    val text: String,
    val date: Int = 0,
) {
    fun isSameMessage(other: PinnedMessage) =
        threadId == other.threadId && messageId == other.messageId && isMms == other.isMms
}

private const val PINNED_MESSAGES = "pinned_messages"

private var Config.allPinned: List<PinnedMessage>
    get() = storedList(PINNED_MESSAGES, PinnedMessage.serializer())
    set(value) = storeList(PINNED_MESSAGES, PinnedMessage.serializer(), value)

/** The pinned messages of [threadId], oldest first. */
fun Config.pinnedMessages(threadId: Long): List<PinnedMessage> =
    allPinned.filter { it.threadId == threadId }.sortedBy { it.date }

fun Config.pinMessage(message: PinnedMessage) {
    allPinned = allPinned.filterNot { it.isSameMessage(message) } + message
}

fun Config.unpinMessage(message: PinnedMessage) {
    allPinned = allPinned.filterNot { it.isSameMessage(message) }
}

/** Takes down the pins of [messages], which are being deleted. */
fun Config.unpinDeleted(messages: List<Message>) {
    val gone = messages.mapTo(HashSet()) { messageSearchKey(it.id, it.isMMS) }
    val kept = allPinned.filterNot { messageSearchKey(it.messageId, it.isMms) in gone }
    if (kept.size != allPinned.size) allPinned = kept
}

/**
 * Which of these pins, oldest first, the banner shows while the messages dated [visible] are on screen: the nearest
 * one above them. With none above, the first on screen, so the banner does not leave while its message is in view.
 * A pin further down is never shown; null hides the banner.
 */
fun List<PinnedMessage>.nearestAbove(visible: IntRange): PinnedMessage? =
    lastOrNull { it.date < visible.first } ?: firstOrNull { it.date in visible }
