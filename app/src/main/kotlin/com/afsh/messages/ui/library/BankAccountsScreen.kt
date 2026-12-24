package com.afsh.messages.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.helpers.Bank
import com.afsh.messages.helpers.BankAccount
import com.afsh.messages.helpers.BankEntry
import com.afsh.messages.helpers.BankMove
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshListRow
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.EmptyState
import com.afsh.messages.ui.components.GroupPosition
import com.afsh.messages.ui.components.GroupedItem
import com.afsh.messages.ui.components.PageCanvas
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.TextAction
import com.afsh.messages.ui.components.rememberDayAndTime
import com.afsh.messages.ui.ltr
import com.afsh.messages.ui.thread.bankMoveText
import com.afsh.messages.ui.thread.tomanText

private const val SHOWN_ENTRIES = 4
private val LOGO_SIZE = 40.dp

/** An account with this month's totals, in rials. */
data class BankAccountSummary(val account: BankAccount, val deposits: Long, val withdrawals: Long)

data class BankAccountsUiState(val loading: Boolean = true, val accounts: List<BankAccountSummary> = emptyList())

/** Each account as a group: its balance and this month, then its latest transactions, each opening its SMS. */
@Composable
fun BankAccountsScreen(
    state: BankAccountsUiState,
    navigation: PageNavigation?,
    onBack: () -> Unit,
    onOpen: (BankEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    PageScaffold(
        title = stringResource(R.string.bank_accounts),
        onBack = onBack,
        navigation = navigation,
        canvas = PageCanvas.GROUPED,
        modifier = modifier,
    ) {
        if (state.loading) return@PageScaffold
        if (state.accounts.isEmpty()) {
            EmptyState(
                icon = AfshIcon.Bank,
                title = stringResource(R.string.bank_accounts_empty),
                text = stringResource(R.string.bank_accounts_empty_text),
                modifier = Modifier.padding(PageContentPadding),
            )
            return@PageScaffold
        }
        LazyColumn(contentPadding = PageContentPadding, verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xl)) {
            state.accounts.forEach { summary ->
                item(key = summary.account.key) { AccountGroup(summary, onOpen) }
            }
        }
    }
}

@Composable
private fun AccountGroup(summary: BankAccountSummary, onOpen: (BankEntry) -> Unit) {
    val account = summary.account
    var all by rememberSaveable { mutableStateOf(false) }
    val entries = if (all) account.entries else account.entries.take(SHOWN_ENTRIES)
    val more = account.entries.size > SHOWN_ENTRIES
    val count = 1 + entries.size + (if (more) 1 else 0)
    Column {
        GroupedItem(GroupPosition.of(0, count)) { AccountHeader(summary) }
        entries.forEachIndexed { index, entry ->
            GroupedItem(GroupPosition.of(index + 1, count)) { EntryRow(entry) { onOpen(entry) } }
        }
        if (more) {
            GroupedItem(GroupPosition.LAST) {
                TextAction(
                    stringResource(if (all) R.string.bank_show_fewer else R.string.bank_show_all),
                    onClick = { all = !all },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AccountHeader(summary: BankAccountSummary) {
    val colors = MaterialTheme.colorScheme
    val account = summary.account
    Column(Modifier.padding(Afsh.spacing.lg), verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { heading() },
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BankLogo(account.bank)
            Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs)) {
                val name = account.bank?.let { stringResource(it.label) } ?: account.sender
                ContentText(name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                numbersText(account)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        account.balance?.let {
            Text(tomanText(it), style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xl)) {
            MonthTotal(stringResource(R.string.bank_month_in), summary.deposits)
            MonthTotal(stringResource(R.string.bank_month_out), summary.withdrawals)
        }
    }
}

/** The name beside it says which bank it is. A sender whose bank is not known gets the plain bank icon. */
@Composable
private fun BankLogo(bank: Bank?) {
    if (bank == null) {
        Icon(
            AfshIcon.Bank.painter(),
            contentDescription = null,
            modifier = Modifier.size(LOGO_SIZE),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Image(
            painterResource(bank.logo),
            contentDescription = null,
            modifier = Modifier.size(LOGO_SIZE).clip(MaterialTheme.shapes.small),
        )
    }
}

/** The account's own number, then each card on it; null when the bank writes neither. */
@Composable
private fun numbersText(account: BankAccount): String? {
    val number = account.ending.ifEmpty { null }?.let { stringResource(R.string.bank_account_ending, ltr(it)) }
    val cards = account.cards.map { stringResource(R.string.bank_card_ending, ltr(it)) }
    return (listOfNotNull(number) + cards).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun MonthTotal(label: String, rials: Long) {
    Column(
        Modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(tomanText(rials), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun EntryRow(entry: BankEntry, onClick: () -> Unit) {
    val deposit = entry.transaction.move == BankMove.DEPOSIT
    AfshListRow(
        // The sign and the word say which way it went; the colour only helps.
        headline = { Text(ltr(if (deposit) "+" else "−") + tomanText(entry.transaction.amount)) },
        headlineColor = if (deposit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        supporting = { Text(rememberDayAndTime(entry.millis)) },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
            ) {
                Text(bankMoveText(entry.transaction.move), style = MaterialTheme.typography.labelMedium)
                Icon(AfshIcon.ChevronForward.painter(), contentDescription = null)
            }
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}
