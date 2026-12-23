package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Transaction SMS in the shapes Iranian banks use. Written for the test; no real account. */
class BankSmsTest {
    private fun check(body: String, move: BankMove, amount: Long, balance: Long?, account: String) =
        assertEquals(
            body,
            listOf(move, amount, balance, account),
            parseBankSms(body)?.let { listOf(it.move, it.amount, it.balance, it.accountEnding) },
        )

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
    fun `Arabic letters, a card and no separators`() {
        check(
            "خريد1,250,000 \nمانده9,750,000 \n1003-12:30 \nکارت1234* \nbki. ir",
            BankMove.WITHDRAWAL,
            1_250_000,
            9_750_000,
            "1234",
        )
        check(
            "واريز5,000,000\nمانده14,750,000\n1003-12:30\nکارت1234*\nbki. ir",
            BankMove.DEPOSIT,
            5_000_000,
            14_750_000,
            "1234",
        )
        check(
            "واریز پل70,000,000\nمانده84,750,000\n1003-12:31\n123456789\nbki. ir",
            BankMove.DEPOSIT,
            70_000_000,
            84_750_000,
            "6789",
        )
        check(
            "برگشت برداشت200,000\nمانده84,950,000\n1003-12:31\nکارت1234*\nbki. ir",
            BankMove.DEPOSIT,
            200_000,
            84_950_000,
            "1234",
        )
    }

    @Test
    fun `the amount on a line of its own, after the account`() {
        check(
            "شعبه كارت\nبرداشت از: 1234567890123\nمبلغ: 2,000,000 ريال\n05/10/02_13:30\nموجودي: 3,600,000 ريال",
            BankMove.WITHDRAWAL,
            2_000_000,
            3_600_000,
            "0123",
        )
        check(
            "*بانک شهر*\nانتقال وجه کارتی\n" +
                "واریز به:1234567890123\nمبلغ:900,000ریال\nموجودی:950,000 ریال\n1405/01/4 12:00:01",
            BankMove.DEPOSIT,
            900_000,
            950_000,
            "0123",
        )
        check(
            "*بانك پاسارگاد*\nكارت\nبرداشت از: 1234.567.89012345.1\nمبلغ: 80,000 ريال\nموجودي: 4,000 ريال",
            BankMove.WITHDRAWAL,
            80_000,
            4_000,
            "3451",
        )
        check(
            "چکاوک\nواریز چک 18/928245 به: 1234567890123\nمبلغ: 7,000,000 ریال\nموجودی: 8,000,000 ریال",
            BankMove.DEPOSIT,
            7_000_000,
            8_000_000,
            "0123",
        )
        check(
            "کیف پول\nبرداشت از :1234567890123456\nمبلغ:50,000 ریال\nموجودی:3 ریال",
            BankMove.WITHDRAWAL,
            50_000,
            3,
            "3456",
        )
    }

    @Test
    fun `a sign decides, whatever the words say`() {
        check(
            "بانك ملي\nانتقال:8,000,000+\nحساب:12345\nمانده:9,000,000\n1003-12:07",
            BankMove.DEPOSIT,
            8_000_000,
            9_000_000,
            "2345",
        )
        check(
            "بانك ملي\nانتقال:8,000,000-\nحساب:12345\nمانده:1,000,000\n1003-12:07",
            BankMove.WITHDRAWAL,
            8_000_000,
            1_000_000,
            "2345",
        )
        check(
            "1234.567.89012345.1\n+7,000,000\n10/01_05:00\nمانده: 8,000,000",
            BankMove.DEPOSIT,
            7_000_000,
            8_000_000,
            "3451",
        )
    }

    @Test
    fun `from the account or into it, in a bank's own words`() {
        check(
            "بلو\nبرداشت پول\nسارا عزیز، 150,000 ریال از حساب شما پرید.\nموجودی: 850,000 ریال\n12:30\n1405.10.02",
            BankMove.WITHDRAWAL,
            150_000,
            850_000,
            "",
        )
        check(
            "بلو\nرندباکس\nسارا عزیز، 150,000 ریال از حساب شما پرید.\n" +
                "البته 50000 ریال هم رند شده و در باکس سفر نشست.\nموجودی: 800,000 ریال",
            BankMove.WITHDRAWAL,
            150_000,
            800_000,
            "",
        )
        check(
            "بلو\nبرگشت پول\nسارا عزیز، 150,000 ریال از خرید فروشگاه به حساب شما برگشت.\nموجودی: 950,000 ریال",
            BankMove.DEPOSIT,
            150_000,
            950_000,
            "",
        )
    }

    @Test
    fun `ads, codes and talk are not transactions`() {
        listOf(
            "خرید 500,000 تومان، 20 درصد تخفیف بگیرید",
            "رمز پویا: 123456\nمبلغ: 2,500,000 ریال\nکارت: 6037****4321",
            "سلام، پول رو واریز کردم",
            "مانده حساب 1,250,000",
            "بانک ملي(هشدار)\nشناسه تاييد برداشت از حساب شما:23493\nمبلغ:2500000 ریال\nبه حساب:38**64",
            "بانک کشاورزی\nانتقال به\n603770*1234\nمبلغ 2,500,000\nرمز\n1234567",
            "بانك ملي\nبرداشت: 1,500.00-\nحساب: 1234567890123\nارز: EUR\nمانده: 200.00",
            "خرید شما انجام شد. مبلغ: 110,000 ریال\nموجودی جدید کیف پول: 100,014",
            "برای کمک، به شماره کارت 6037991112345678 پرداخت فرمایید\nexample.ir/1234567",
            "از 1403/12/06 تا 1403/12/23 به ازای حداقل 1,000,000 تومان خرید",
            "مبلغ صورتحساب 1180000 ماه: خرداد\nقابل پرداخت: 1180000ریال",
            "9,000,000+ریال\nتخفیف برای خرید\n09120000000",
            "2 روز از مهلت پرداخت قبض باقی مانده است: 1234567",
            "جلسه ساعت 1430",
        ).forEach { assertNull(it, parseBankSms(it)) }
    }

    private fun entry(at: Long, account: String, balance: Long? = null, thread: Long = 1, bank: Bank? = Bank.MELLAT) =
        BankEntry(at, BankTransaction(BankMove.DEPOSIT, 1000, balance, account), thread, "ملت", bank)

    @Test
    fun `accounts keep their newest balance and order`() {
        val accounts = bankAccounts(
            listOf(entry(10, "1111", 5), entry(30, "1111"), entry(20, "1111", 9), entry(40, "2222", 7)),
        )
        assertEquals(listOf("2222", "1111"), accounts.map { it.account })
        assertEquals(9L, accounts[1].balance)
        assertEquals(listOf(30L, 20L, 10L), accounts[1].entries.map { it.millis })
    }

    @Test
    fun `one account texted about from two numbers is one account`() {
        val accounts = bankAccounts(
            listOf(
                entry(10, "1234567890123", thread = 1, bank = Bank.KARAFARIN),
                entry(20, "1234567890123", balance = 8, thread = 2, bank = null),
                entry(30, "5678", thread = 3, bank = null),
                entry(40, "5678", thread = 4, bank = null),
            ),
        )
        assertEquals(listOf(null, null, Bank.KARAFARIN), accounts.map { it.bank })
        assertEquals(8L, accounts.last().balance)
    }

    @Test
    fun `a bank is named by its sender, its name or its site`() {
        assertEquals(Bank.KARAFARIN, Bank.of("B.Karafarin", "شعبه کارت"))
        assertEquals(Bank.MELLI, Bank.of("9830009417", "بانك ملي\nانتقال:8,000,000+"))
        assertEquals(Bank.KESHAVARZI, Bank.of("+989999944444", "خريد500,000\nbki. ir"))
        assertEquals(Bank.BLU, Bank.of("+989999987641", "بلو\nواریز پول"))
        assertNull(Bank.of("+989120000000", "سلام، بلوز آبی رو بیار"))
    }
}
