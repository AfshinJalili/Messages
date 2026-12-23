package com.afsh.messages.activities

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.helpers.Bank
import com.afsh.messages.helpers.BankAccount
import com.afsh.messages.helpers.BankEntry
import com.afsh.messages.helpers.BankMove
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.InboxFilter
import com.afsh.messages.helpers.SEARCHED_MESSAGE_ID
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.helpers.bankAccounts
import com.afsh.messages.helpers.calendarDate
import com.afsh.messages.helpers.category
import com.afsh.messages.helpers.parseBankSms
import com.afsh.messages.ui.library.BankAccountsScreen
import com.afsh.messages.ui.library.BankAccountsUiState
import com.afsh.messages.ui.library.BankAccountSummary

/** Library / bank accounts: what bank SMS say about each account. Read on this phone; nothing is stored or sent. */
class BankAccountsActivity : ComposePageActivity() {
    private var state by mutableStateOf(BankAccountsUiState())

    @Composable
    override fun Page() = BankAccountsScreen(state, libraryNavigation(), onBack = ::finish, onOpen = ::open)

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun reload() {
        ensureBackgroundThread {
            val locked = ChatLock.from(this).threads
            // A friend writing "حساب ... مانده" is not a bank.
            val senders = conversationsDB.getAll()
                .filter { it.threadId !in locked && it.category() != InboxFilter.PERSONAL }
                .associate { it.threadId to it.title }
            val entries = messagesDB.getBankTexts(MESSAGE_LIMIT).mapNotNull { message ->
                val sender = senders[message.threadId] ?: return@mapNotNull null
                val transaction = parseBankSms(message.body) ?: return@mapNotNull null
                val bank = Bank.of(sender, message.body)
                BankEntry(message.millis(), transaction, message.threadId, sender, bank, message.id)
            }
            val accounts = bankAccounts(entries).map(::summary)
            runOnUiThread { state = BankAccountsUiState(loading = false, accounts = accounts) }
        }
    }

    private fun summary(account: BankAccount): BankAccountSummary {
        val calendar = config.calendarSystem
        val month = calendarDate(System.currentTimeMillis(), calendar).calendarMonth
        val thisMonth = account.entries
            .filter { calendarDate(it.millis, calendar).calendarMonth == month }
            .map { it.transaction }
        fun total(move: BankMove) = thisMonth.filter { it.move == move }.sumOf { it.amount }
        return BankAccountSummary(account, deposits = total(BankMove.DEPOSIT), withdrawals = total(BankMove.WITHDRAWAL))
    }

    private fun open(entry: BankEntry) = startActivity(
        Intent(this, ThreadActivity::class.java)
            .putExtra(THREAD_ID, entry.threadId)
            .putExtra(THREAD_TITLE, entry.sender)
            .putExtra(SEARCHED_MESSAGE_ID, entry.messageId),
    )

    private companion object {
        /** Years of transactions for most people, and still read in a moment. */
        const val MESSAGE_LIMIT = 3000
    }
}
