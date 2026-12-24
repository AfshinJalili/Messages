package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
import com.afsh.messages.helpers.transactionsInMonthOf
import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import com.afsh.messages.ui.inbox.InboxUiState
import com.afsh.messages.ui.library.BankAccountSummary
import com.afsh.messages.ui.library.BankAccountsScreen
import com.afsh.messages.ui.library.BankAccountsUiState
import com.afsh.messages.ui.library.LockedChatsScreen
import com.afsh.messages.ui.library.LockedChatsUiState
import com.afsh.messages.ui.ltr
import com.afsh.messages.ui.search.SearchUiState
import java.util.Calendar
import java.util.GregorianCalendar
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

    /** 1 Dey 1404 is 22 December 2025 and 1 Bahman is 21 January 2026, so neither end is a Gregorian month's. */
    @Test
    fun theMonthsTotalsFollowTheJalaliMonth() {
        fun day(year: Int, month: Int, day: Int) = GregorianCalendar(year, month, day, 12, 0).timeInMillis
        val deposit = checkNotNull(parseBankSms(KESHAVARZI))
        val days = listOf(day(2025, Calendar.DECEMBER, 21), day(2025, Calendar.DECEMBER, 22), day(2026, Calendar.JANUARY, 20))
        val account = bankAccounts(days.mapIndexed { index, millis -> BankEntry(millis, deposit.copy(amount = index + 1L), 1, "Bank", null) }).single()

        fun amounts(now: Long) = account.transactionsInMonthOf(now).map { it.amount }.sorted()
        check(amounts(day(2025, Calendar.DECEMBER, 21)) == listOf(1L)) { "Azar: ${amounts(day(2025, Calendar.DECEMBER, 21))}" }
        check(amounts(day(2026, Calendar.JANUARY, 5)) == listOf(2L, 3L)) { "Dey: ${amounts(day(2026, Calendar.JANUARY, 5))}" }
        check(amounts(day(2026, Calendar.JANUARY, 21)).isEmpty()) { "Bahman: ${amounts(day(2026, Calendar.JANUARY, 21))}" }
    }

    /** Keshavarzi writes the card of a purchase and the account of a transfer; the balances say they are one. */
    @Test
    fun aCardAndItsAccountAreOneGroup() {
        compose.setContent {
            TestTheme { BankAccountsScreen(accounts, navigation = null, onBack = {}, onOpen = {}) }
        }
        val keshavarzi = compose.activity.getString(R.string.bank_name_keshavarzi)
        val both = hasText("6789", substring = true) and hasText("1234", substring = true)
        compose.onNode(hasText(keshavarzi)).assert(both)
        compose.onNodeWithText("200,000", substring = true, useUnmergedTree = true).assertExists()
    }

    /** "Account ending 3451" twice over would say nothing, so both are written whole; the others keep their ending. */
    @Test
    fun accountsThatEndAlikeAreWrittenWhole() {
        compose.setContent {
            TestTheme { BankAccountsScreen(accounts, navigation = null, onBack = {}, onOpen = {}) }
        }
        listOf("1234567890123451", "987654321003451").forEach { number ->
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(number, substring = true))
            compose.onNode(hasText(number, substring = true)).assertIsDisplayed()
        }
        val short = compose.activity.getString(R.string.bank_account_ending, ltr("6789"))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(short, substring = true))
        compose.onNode(hasText(short, substring = true)).assertIsDisplayed()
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
        val unread = father.mapIndexed { index, row ->
            row.copy(conversation = row.conversation.copy(read = index > 0, unreadCount = if (index > 0) 0 else 3), pinned = index > 0)
        }.sortedByDescending { it.pinned }
        val captures = VariantCapture(compose)
        captures.show { page ->
            when (page) {
                0 -> BankAccountsScreen(accounts, navigation = null, onBack = {}, onOpen = {})
                1 -> TestInbox(InboxUiState(rows = father))
                2 -> TestInbox(InboxUiState(), search = SearchUiState(open = true, query = "پدر", matches = found))
                3 -> LockedChatsScreen(LockedChatsUiState(open = true, rows = unread), onEvent = {})
                4 -> TestInbox(InboxUiState(rows = father, lockedUnread = true))
                5 -> LockedChatsScreen(LockedChatsUiState(open = true, rows = unread, selected = setOf(1L)), onEvent = {})
            }
        }
        captures.captureEach(listOf("bank-accounts", "inbox-two-numbers", "search-two-numbers", "locked-chats-list", "inbox-locked-dot", "locked-chats-selecting"))
    }

    private val accounts: BankAccountsUiState by lazy {
        val texts = listOf(KESHAVARZI, KESHAVARZI_ACCOUNT, PASARGAD, PASARGAD_TOO, BLU, MELLAT, UNKNOWN)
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
        const val KESHAVARZI_ACCOUNT = "واريز پل2,000,000\nمانده11,000,000\n1002-12:30\n123456789\nbki. ir"
        const val MELLAT = "ملت\n\nحساب1234567\nبرداشت7,350,000\nمانده1,402,566,310"
        const val UNKNOWN = "برداشت:2,500,000\nحساب:0123456789\nمانده:18,250,000"
        const val PASARGAD =
            "*بانك پاسارگاد*\nكارت\nبرداشت از: 1234.567.89012345.1\nمبلغ: 80,000 ريال\nموجودي: 4,000 ريال"
        const val PASARGAD_TOO =
            "*بانك پاسارگاد*\nكارت\nبرداشت از: 9876.543.2100345.1\nمبلغ: 90,000 ريال\nموجودي: 7,000 ريال"
        const val BLU = "بلو\nبرداشت پول\nسارا عزیز، 150,000 ریال از حساب شما پرید.\nموجودی: 850,000 ریال"
    }
}
