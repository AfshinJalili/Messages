package com.afsh.messages.ui.thread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.afsh.messages.R
import com.afsh.messages.helpers.BankMove
import com.afsh.messages.helpers.PinnedMessage
import com.afsh.messages.helpers.ScamSign
import com.afsh.messages.helpers.rialsToToman
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshSheet
import com.afsh.messages.ui.components.AfshSheetItem
import com.afsh.messages.ui.components.BankLogo
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.SmallBankLogoSize
import com.afsh.messages.ui.components.TextAction
import com.afsh.messages.ui.components.dayAndTime

/** Rials as people say them, grouped in the app's digits: "۲۵۰٬۰۰۰ تومان". */
@Composable
fun tomanText(rials: Long): String =
    stringResource(
        R.string.toman_amount,
        String.format(LocalConfiguration.current.locales[0], "%,d", rialsToToman(rials)),
    )

@Composable
fun bankMoveText(move: BankMove): String =
    stringResource(if (move == BankMove.DEPOSIT) R.string.bank_deposit else R.string.bank_withdrawal)

/** Over a bank's SMS: what moved and what is left, readable before the SMS itself, which stays below. */
@Composable
internal fun BankSummary(note: BankNote) {
    val transaction = note.transaction
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = colors.surface,
        contentColor = colors.onSurface,
    ) {
        Row(
            Modifier.padding(Afsh.spacing.md).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            BankLogo(note.bank, SmallBankLogoSize)
            Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs)) {
                Text(
                    bankMoveText(transaction.move),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(tomanText(transaction.amount), style = MaterialTheme.typography.titleLarge)
                transaction.balance?.let {
                    Text(
                        stringResource(R.string.bank_balance, tomanText(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Under a message that looks like a scam: that it does, why, and the way to block its sender. */
@Composable
internal fun ScamWarning(sign: ScamSign, onBlock: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.small, color = colors.errorContainer, contentColor = colors.onErrorContainer) {
        Column(Modifier.padding(start = Afsh.spacing.md, top = Afsh.spacing.md, end = Afsh.spacing.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
                Icon(AfshIcon.ScamWarning.painter(), contentDescription = null, tint = colors.error)
                Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs)) {
                    Text(
                        stringResource(R.string.scam_title),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(stringResource(sign.reason), style = MaterialTheme.typography.bodySmall)
                }
            }
            TextAction(stringResource(R.string.scam_block), onClick = onBlock, modifier = Modifier.align(Alignment.End))
        }
    }
}

/**
 * Under the top bar: the nearest pinned message above what is on screen. A tap goes to it, and the banner moves on
 * to the one before. With several, the button at the end lists them all; with one, it takes the pin down.
 */
@Composable
internal fun PinnedBanner(
    shown: PinnedMessage,
    all: List<PinnedMessage>,
    onOpen: (PinnedMessage) -> Unit,
    onUnpin: (PinnedMessage) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var listing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(all.size) { if (all.size <= 1) listing = false }
    Surface(
        onClick = { onOpen(shown) },
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
    ) {
        Row(
            Modifier.padding(start = Afsh.spacing.lg, end = Afsh.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            Icon(AfshIcon.Pin.painter(filled = true), contentDescription = null, tint = colors.primary)
            Column(Modifier.weight(1f).padding(vertical = Afsh.spacing.sm)) {
                Text(
                    if (all.size > 1) {
                        stringResource(R.string.pinned_message_of, (all.indexOf(shown) + 1).coerceAtLeast(1), all.size)
                    } else {
                        stringResource(R.string.pinned_message)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                )
                ContentText(
                    shown.text.replace('\n', ' '),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (all.size > 1) {
                IconButton(onClick = { listing = true }) {
                    Icon(AfshIcon.List.painter(), contentDescription = stringResource(R.string.pinned_messages))
                }
            } else {
                IconButton(onClick = { onUnpin(shown) }) {
                    Icon(AfshIcon.Close.painter(), contentDescription = stringResource(R.string.unpin_message))
                }
            }
        }
    }
    if (listing) PinnedSheet(all, onOpen, onUnpin, onDismiss = { listing = false })
}

/** Every pinned message, newest first: a tap goes to it, the cross takes its pin down. */
@Composable
private fun PinnedSheet(
    pinned: List<PinnedMessage>,
    onOpen: (PinnedMessage) -> Unit,
    onUnpin: (PinnedMessage) -> Unit,
    onDismiss: () -> Unit,
) = AfshSheet(title = stringResource(R.string.pinned_messages), onDismiss = onDismiss) {
    val context = LocalContext.current
    pinned.asReversed().forEach { pin ->
        AfshSheetItem(
            label = pin.text.replace('\n', ' '),
            icon = AfshIcon.Pin,
            supporting = dayAndTime(context, pin.date * 1000L),
            onClick = { dismissThen { onOpen(pin) } },
            trailing = {
                IconButton(onClick = { onUnpin(pin) }) {
                    Icon(AfshIcon.Close.painter(), contentDescription = stringResource(R.string.unpin_message))
                }
            },
        )
    }
}
