package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.activities.BankAccountsActivity
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.helpers.Bank
import com.afsh.messages.helpers.BankEntry
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.bankAccounts
import com.afsh.messages.helpers.parseBankSms
import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import com.afsh.messages.ui.inbox.InboxUiState
import com.afsh.messages.ui.library.BankAccountSummary
import com.afsh.messages.ui.library.BankAccountsScreen
import com.afsh.messages.ui.library.BankAccountsUiState
import com.afsh.messages.ui.library.LockedChatsScreen
import com.afsh.messages.ui.library.LockedChatsUiState
import com.afsh.messages.ui.search.SearchUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Bank SMS as banks write them, Arabic letters and all, read into accounts named after their bank. */
@RunWith(AndroidJUnit4::class)
class BankAccountsChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The sender's number says nothing of the bank; only the SMS does. */
    @Test
    fun theBankIsNamedFromItsSmsOnTheDevice() = ScreenRecording.of("bank-accounts") {
        val context = compose.activity
        val sms = ProviderSms(context, uniqueTestNumber(), KESHAVARZI, read = true)
        try {
            val repository = ConversationRepository.from(context)
            repository.insertOrUpdate(checkNotNull(repository.conversation(sms.threadId)))
            context.messagesDB.insertOrUpdate(
                fixtureMessage(sms.id, sms.body, sms.threadId, date = (sms.date / 1000).toInt(), address = sms.address),
            )
            ActivityScenario.launch(BankAccountsActivity::class.java).use {
                val bank = hasText(context.getString(R.string.bank_name_keshavarzi), substring = true)
                compose.waitUntil(TIMEOUT_MS) {
                    compose.onAllNodes(bank, useUnmergedTree = true)
                        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                Screenshots.capture("device-bank-accounts")
            }
        } finally {
            sms.delete()
            context.messagesDB.deleteThreadMessages(sms.threadId)
            context.conversationsDB.deleteThreadId(sms.threadId)
        }
    }

    @Test
    fun aTransactionOpensItsSms() {
        val opened = mutableListOf<BankEntry>()
        compose.setContent {
            TestTheme { BankAccountsScreen(accounts, navigation = null, onBack = {}, onOpen = { opened += it }) }
        }
        compose.onNodeWithText("125,000", substring = true, useUnmergedTree = true).performClick()
        check(opened.single().messageId == 1L) { "Opened $opened" }
    }

    @Test
    fun bankAccountsLockedChatsAndNumbersAreCaptured() {
        val father = listOf("0317", "0328").mapIndexed { index, ending ->
            inboxRow(fixtureConversation(index + 1L, "پدر", snippet = "رسیدم خونه", phone = "+98912000$ending"))
                .copy(numberLabel = ending)
        }
        val found = father.map { row ->
            val result = SearchResult(
                CONVERSATION_SEARCH_RESULT_ID, row.conversation.title, row.conversation.phoneNumber, "12:30", row.threadId, "",
                numberLabel = row.numberLabel,
            )
            SearchMatch(result)
        }
        val captures = VariantCapture(compose)
        captures.show { page ->
            when (page) {
                0 -> BankAccountsScreen(accounts, navigation = null, onBack = {}, onOpen = {})
                1 -> TestInbox(InboxUiState(rows = father))
                2 -> TestInbox(InboxUiState(), search = SearchUiState(open = true, query = "پدر", matches = found))
                3 -> LockedChatsScreen(LockedChatsUiState(open = true, rows = father), onEvent = {})
            }
        }
        captures.captureEach(listOf("bank-accounts", "inbox-two-numbers", "search-two-numbers", "locked-chats-list"))
    }

    private val accounts: BankAccountsUiState by lazy {
        val texts = listOf(KESHAVARZI, PASARGAD, BLU)
        val entries = texts.mapIndexed { index, body ->
            BankEntry(
                millis = localTime(12, daysAgo = index),
                transaction = checkNotNull(parseBankSms(body)) { "Not read as a transaction: $body" },
                threadId = index + 1L,
                sender = "98300094$index",
                bank = Bank.of("98300094$index", body),
                messageId = index + 1L,
            )
        }
        val summaries = bankAccounts(entries).map { BankAccountSummary(it, deposits = 50_000_000, withdrawals = 2_480_000) }
        BankAccountsUiState(loading = false, accounts = summaries)
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val KESHAVARZI = "خريد1,250,000 \nمانده9,750,000 \n1003-12:30 \nکارت1234* \nbki. ir"
        const val PASARGAD =
            "*بانك پاسارگاد*\nكارت\nبرداشت از: 1234.567.89012345.1\nمبلغ: 80,000 ريال\nموجودي: 4,000 ريال"
        const val BLU = "بلو\nبرداشت پول\nسارا عزیز، 150,000 ریال از حساب شما پرید.\nموجودی: 850,000 ریال"
    }
}
