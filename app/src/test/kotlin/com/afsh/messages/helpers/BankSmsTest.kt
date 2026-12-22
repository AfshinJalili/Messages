package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Transaction SMS in the shapes Iranian banks use. Written for the test; no real account. */
class BankSmsTest {
    private fun check(body: String, move: BankMove, amount: Long, balance: Long?, account: String) =
        assertEquals(body, BankTransaction(move, amount, balance, account), parseBankSms(body))

    @Test
    fun `a labelled withdrawal and deposit`() {
        check(
            "برداشت:2,500,000\nحساب:0123456789\nمانده:18,250,000\n0930-14:20",
            BankMove.WITHDRAWAL,
            2_500_000,
            18_250_000,
            "6789",
        )
        check("واریز:45,000,000\nحساب:0123456789\nمانده:63,250,000", BankMove.DEPOSIT, 45_000_000, 63_250_000, "6789")
        check(
            "*بانک ملت*\nحساب1234567890\nبرداشت500,000\nمانده1,234,567\n05/09/30-12:31",
            BankMove.WITHDRAWAL,
            500_000,
            1_234_567,
            "7890",
        )
        check(
            "خرید: ۱٬۲۰۰٬۰۰۰ ریال\nکارت: 6037****4321\nموجودی: ۸٬۴۰۰٬۰۰۰ ریال",
            BankMove.WITHDRAWAL,
            1_200_000,
            8_400_000,
            "4321",
        )
    }

    @Test
    fun `an amount with only a sign`() {
        check(
            "حساب 123.456.7891\n-250,000\n09/30_14:20\nمانده: 3,123,456",
            BankMove.WITHDRAWAL,
            250_000,
            3_123_456,
            "7891",
        )
        check("حساب 123.456.7891\n750,000+\nمانده: 3,873,456", BankMove.DEPOSIT, 750_000, 3_873_456, "7891")
    }

    @Test
    fun `a sentence with the amount first, in toman too`() {
        check(
            "علی عزیز، 120,000 ریال از حساب شما برداشت شد.\nموجودی: 2,300,000 ریال",
            BankMove.WITHDRAWAL,
            120_000,
            2_300_000,
            "",
        )
        check("50,000 تومان به حساب شما واریز شد. موجودی: 280,000 تومان", BankMove.DEPOSIT, 500_000, 2_800_000, "")
    }

    @Test
    fun `ads, codes and talk are not transactions`() {
        listOf(
            "خرید 500,000 تومان، 20 درصد تخفیف بگیرید",
            "رمز پویا: 123456\nمبلغ: 2,500,000 ریال\nکارت: 6037****4321",
            "سلام، پول رو واریز کردم",
            "مانده حساب 1,250,000",
            "جلسه ساعت 1430",
        ).forEach { assertNull(it, parseBankSms(it)) }
    }

    @Test
    fun `accounts keep their newest balance and order`() {
        fun entry(at: Long, account: String, balance: Long?) =
            BankEntry(at, BankTransaction(BankMove.DEPOSIT, 1000, balance, account))
        val accounts = bankAccounts(
            listOf(
                Triple(1L, "ملت", entry(10, "1111", 5)),
                Triple(1L, "ملت", entry(30, "1111", null)),
                Triple(1L, "ملت", entry(20, "1111", 9)),
                Triple(1L, "ملت", entry(40, "2222", 7)),
            ),
        )
        assertEquals(listOf("2222", "1111"), accounts.map { it.account })
        assertEquals(9L, accounts[1].balance)
        assertEquals(listOf(30L, 20L, 10L), accounts[1].entries.map { it.millis })
    }
}
