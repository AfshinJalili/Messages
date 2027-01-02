package com.afsh.messages.activities

import android.app.Activity
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.SenderFilter
import com.afsh.messages.helpers.blockNumbersOnPhone
import com.afsh.messages.helpers.senderStanding
import com.afsh.messages.helpers.setSenderFilter
import com.afsh.messages.helpers.unblockNumbersOnPhone
import com.afsh.messages.ui.components.confirm
import com.afsh.messages.ui.components.showAfshDialog
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.spam.SpamAndBlockingSheet

/**
 * Who the Spam and blocking sheet acts on. [threadIds] are their conversations, whose spam Never spam brings
 * back. [name] is the sender's name, or null for several. [canBlock] is false when a group is among them.
 */
data class SpamSenders(val numbers: List<String>, val threadIds: List<Long>, val name: String?, val canBlock: Boolean)

/**
 * Opens the Spam and blocking sheet for [senders] and applies the choice at once, with Undo: no confirmation,
 * except before Android blocks a number, which reaches past this app. [offerUndo] shows the host's Undo;
 * [onChanged] runs on the main thread after every change and every undo.
 */
fun Activity.openSpamAndBlocking(
    senders: SpamSenders,
    offerUndo: (message: String, undo: () -> Unit) -> Unit,
    onChanged: () -> Unit,
) {
    val numbers = senders.numbers.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (numbers.isEmpty()) return
    val who = senders.name?.takeIf { numbers.size == 1 }
        ?: resources.getQuantityString(R.plurals.sender_count, numbers.size, numbers.size)
    ensureBackgroundThread {
        val standing = senderStanding(numbers)
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            showAfshDialog { dismiss ->
                var currentStanding by remember { mutableStateOf(standing) }
                SpamAndBlockingSheet(
                    who = who,
                    standing = currentStanding,
                    canBlock = senders.canBlock,
                    onFilter = { filter ->
                        if (filter != currentStanding.filter) {
                            val previousFilter = currentStanding.filter
                            currentStanding = currentStanding.copy(filter = filter)
                            setFilter(
                                numbers = numbers,
                                threadIds = senders.threadIds,
                                filter = filter,
                                offerUndo = offerUndo,
                                onChanged = onChanged,
                                onUndone = { currentStanding = currentStanding.copy(filter = previousFilter) },
                            )
                        }
                    },
                    onBlock = { blocked ->
                        if (blocked) {
                            confirmBlock(
                                numbers = numbers,
                                threadIds = senders.threadIds,
                                name = senders.name,
                                offerUndo = offerUndo,
                                onChanged = onChanged,
                                onStandingChanged = { isBlocked ->
                                    currentStanding = currentStanding.copy(blockedOnPhone = isBlocked)
                                },
                            )
                        } else {
                            unblock(
                                numbers = numbers,
                                offerUndo = offerUndo,
                                onChanged = onChanged,
                                onStandingChanged = { isBlocked ->
                                    currentStanding = currentStanding.copy(blockedOnPhone = isBlocked)
                                },
                            )
                        }
                    },
                    onOpenRules = { startActivity(Intent(this, BlockRulesActivity::class.java)) },
                    onDismiss = dismiss,
                )
            }
        }
    }
}

/** Unblock from the blocked conversation's composer: the switch in the sheet, without the sheet. */
fun Activity.unblockOnPhone(
    numbers: List<String>,
    offerUndo: (message: String, undo: () -> Unit) -> Unit,
    onChanged: () -> Unit,
) = unblock(numbers, offerUndo, onChanged)

private fun Activity.setFilter(
    numbers: List<String>,
    threadIds: List<Long>,
    filter: SenderFilter,
    offerUndo: (String, () -> Unit) -> Unit,
    onChanged: () -> Unit,
    onUndone: () -> Unit = {},
) = ensureBackgroundThread {
    val undo = setSenderFilter(numbers, threadIds, filter)
    runOnUiThread {
        onChanged()
        val message = getString(
            when (filter) {
                SenderFilter.AUTOMATIC -> R.string.sender_filter_set_automatic
                SenderFilter.ALWAYS_SPAM -> R.string.sender_filter_set_always
                SenderFilter.NEVER_SPAM -> R.string.sender_filter_set_never
            },
        )
        offerUndo(message) {
            ensureBackgroundThread {
                undo()
                runOnUiThread {
                    onUndone()
                    onChanged()
                }
            }
        }
    }
}

private fun Activity.confirmBlock(
    numbers: List<String>,
    threadIds: List<Long>,
    name: String?,
    offerUndo: (String, () -> Unit) -> Unit,
    onChanged: () -> Unit,
    onStandingChanged: (Boolean) -> Unit = {},
) {
    val count = numbers.size
    confirm(
        title = if (count == 1 && name != null) {
            resources.getQuantityString(R.plurals.block_on_phone_title, 1, isolate(name))
        } else {
            resources.getQuantityString(R.plurals.block_on_phone_title, count, count)
        },
        explanation = resources.getQuantityString(R.plurals.block_on_phone_text, count),
        confirmLabel = resources.getQuantityString(R.plurals.block_on_phone, count),
        destructive = true,
    ) {
        ensureBackgroundThread {
            if (!blockNumbersOnPhone(numbers)) return@ensureBackgroundThread
            threadIds.forEach(MessagingEvents::clearConversationNotification)
            runOnUiThread {
                onStandingChanged(true)
                onChanged()
                offerUndo(getString(R.string.sender_blocked_on_phone)) {
                    ensureBackgroundThread {
                        if (!unblockNumbersOnPhone(numbers)) return@ensureBackgroundThread
                        runOnUiThread {
                            onStandingChanged(false)
                            onChanged()
                        }
                    }
                }
            }
        }
    }
}

private fun Activity.unblock(
    numbers: List<String>,
    offerUndo: (String, () -> Unit) -> Unit,
    onChanged: () -> Unit,
    onStandingChanged: (Boolean) -> Unit = {},
) = ensureBackgroundThread {
    if (!unblockNumbersOnPhone(numbers)) return@ensureBackgroundThread
    runOnUiThread {
        onStandingChanged(false)
        onChanged()
        offerUndo(getString(R.string.sender_unblocked_on_phone)) {
            ensureBackgroundThread {
                if (!blockNumbersOnPhone(numbers)) return@ensureBackgroundThread
                runOnUiThread {
                    onStandingChanged(true)
                    onChanged()
                }
            }
        }
    }
}
