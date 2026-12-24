package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which of the numbers a bank writes are one account. Made-up numbers and sums. */
class BankAccountsTest {
    private var clock = 0L

    /** An SMS a minute after the last: [change] rials moved on [number], leaving [balance]. */
    private fun sms(
        number: String,
        change: Long,
        balance: Long?,
        card: Boolean = false,
        thread: Long = 1,
        bank: Bank? = Bank.KESHAVARZI,
    ): BankEntry {
        clock++
        val move = if (change < 0) BankMove.WITHDRAWAL else BankMove.DEPOSIT
        val transaction = BankTransaction(move, kotlin.math.abs(change), balance, number, card)
        return BankEntry(clock * 60_000, transaction, thread, "بانک", bank, clock)
    }

    private fun card(change: Long, balance: Long?, number: String = CARD) = sms(number, change, balance, card = true)

    private fun BankAccount.name() = listOf(ending) + cards

    private fun names(entries: List<BankEntry>) = bankAccounts(entries).map { it.name() }

    @Test
    fun `a card and an account whose balances follow each other are one`() {
        val account = bankAccounts(
            listOf(
                card(-100_000, 1_912_345),
                sms(ACCOUNT, -500_000, 1_412_345),
                card(-12_000, 1_400_345),
                sms(ACCOUNT, 3_000_000, 4_400_345),
            ),
        ).single()
        assertEquals(listOf("6789", "1234"), account.name())
        assertEquals(4_400_345L, account.balance)
        assertEquals(4, account.entries.size)
    }

    @Test
    fun `a card and an account that each follow only their own balance are two`() {
        val entries = listOf(
            card(-100_000, 1_912_345),
            sms(ACCOUNT, -500_000, 70_500_000),
            card(-12_000, 1_900_345),
            sms(ACCOUNT, 3_000_000, 73_500_000),
            card(-345, 1_900_000),
        )
        assertEquals(listOf(listOf("", "1234"), listOf("6789")), names(entries))
    }

    @Test
    fun `money moved between the reader's own accounts does not make them one`() {
        val entries = listOf(
            card(-1_000, 5_000_000),
            sms(ACCOUNT, 1_000, 9_000_123),
            card(-5_000_000, 0),
            sms(ACCOUNT, 5_000_000, 14_000_123),
            card(5_000_000, 5_000_000),
            sms(ACCOUNT, -5_000_000, 9_000_123),
        )
        assertEquals(2, bankAccounts(entries).size)
    }

    @Test
    fun `with little to go by, a bank's cards are on its only account`() {
        assertEquals(listOf(listOf("6789", "1234")), names(listOf(card(-100_000, null), sms(ACCOUNT, 7, 5_000_000))))
        val later = listOf(card(-100_000, 912_345), sms(ACCOUNT, 700, 5_000_000), card(-5, null, number = "5555"))
        assertEquals(listOf(listOf("6789", "5555", "1234")), names(later))
    }

    @Test
    fun `two accounts of one bank stay two, and each keeps its card`() {
        val entries = listOf(
            card(-100_000, 1_912_345),
            sms(ACCOUNT, -500_000, 1_412_345),
            card(-300_000, 60_054_321, number = "5555"),
            sms(OTHER_ACCOUNT, -54_000, 60_000_321),
            card(-12_000, 1_400_345),
            card(-321, 60_000_000, number = "5555"),
        )
        assertEquals(listOf(listOf("4321", "5555"), listOf("6789", "1234")), names(entries))
        val unlinked = listOf(sms(ACCOUNT, 1, 5_000_000), sms(OTHER_ACCOUNT, 1, 7_000_000), card(-1, null))
        assertEquals(3, bankAccounts(unlinked).size)
    }

    @Test
    fun `a new card on the same account carries on from the old one's balance`() {
        val entries = listOf(
            card(-100_000, 1_912_345),
            card(-12_345, 1_900_000, number = "5555"),
            card(-1, 1_899_999, number = "5555"),
        )
        assertEquals(listOf(listOf("", "5555", "1234")), names(entries))
    }

    @Test
    fun `one transaction texted for the card and for the account counts once`() {
        val account = bankAccounts(
            listOf(
                card(-100_000, 1_912_345),
                sms(ACCOUNT, -100_000, 1_912_345),
                card(-12_000, 1_900_345),
                sms(ACCOUNT, -12_000, 1_900_345),
            ),
        ).single()
        assertEquals(listOf(12_000L, 100_000L), account.entries.map { it.transaction.amount })
    }

    @Test
    fun `the end of a number is that number, unless two end so`() {
        assertEquals(listOf(listOf("6789")), names(listOf(sms("56789", 1, 5), sms(ACCOUNT, 1, 900))))
        val ambiguous = listOf(sms("6789", 1, 5), sms("0200006789", 1, 900), sms("0100006789", 1, 70))
        assertEquals(3, bankAccounts(ambiguous).size)
        assertEquals(3, bankAccounts(ambiguous).map { it.key }.distinct().size)
    }

    @Test
    fun `accounts of one bank that end alike are marked`() {
        val alike = listOf(sms("1234567890006789", 1, 5), sms(ACCOUNT, 1, 900), sms(OTHER_ACCOUNT, 1, 70))
        val elsewhere = sms("5556789", 1, 3, thread = 2, bank = Bank.MELLAT)
        val marked = bankAccounts(alike + elsewhere).filter { it.endsLikeAnother }.map { it.number }
        assertEquals(setOf("1234567890006789", ACCOUNT), marked.toSet())
    }

    @Test
    fun `an SMS without a number joins by its balance, or when it has none`() {
        val base = sms(ACCOUNT, 1_000, 1_912_345)
        assertEquals(1, bankAccounts(listOf(base, sms("", -12_345, 1_900_000))).size)
        assertEquals(1, bankAccounts(listOf(base, sms("", -12_345, null))).size)
        assertEquals(2, bankAccounts(listOf(base, sms("", -12_345, 4_937))).size)
    }

    @Test
    fun `accounts keep their newest balance and order`() {
        val entries = listOf(sms("1111", 1, 5), sms("1111", 1, 9), sms("1111", 1, null), sms("2222", 1, 7))
        val accounts = bankAccounts(entries.reversed())
        assertEquals(listOf("2222", "1111"), accounts.map { it.number })
        assertEquals(9L, accounts[1].balance)
        assertEquals(listOf(3L, 2L, 1L), accounts[1].entries.map { it.messageId })
    }

    @Test
    fun `one account texted about from two numbers is one account`() {
        val accounts = bankAccounts(
            listOf(
                sms("1234567890123", 1, null, thread = 1, bank = Bank.KARAFARIN),
                sms("1234567890123", 1, 8, thread = 2, bank = null),
                sms("5678", 1, null, thread = 3, bank = null),
                sms("5678", 1, null, thread = 4, bank = null),
            ),
        )
        assertEquals(listOf(null, null, Bank.KARAFARIN), accounts.map { it.bank })
        assertEquals(8L, accounts.last().balance)
    }

    @Test
    fun `a bank's own brand does not split an account`() {
        val entries = listOf(
            sms("1234567890123", 1, 8, bank = Bank.KARAFARIN),
            sms("1234567890123", 1, 9, bank = Bank.KARAFARIN),
            sms("1234567890123", 1, 10, thread = 2, bank = Bank.HIBANK),
        )
        assertEquals(listOf(Bank.KARAFARIN), bankAccounts(entries).map { it.bank })
    }

    private companion object {
        const val CARD = "1234"
        const val ACCOUNT = "0123456789"
        const val OTHER_ACCOUNT = "0987654321"
    }
}
