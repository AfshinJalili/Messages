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
    fun `accounts written with dashes, dots or slashes`() {
        check(
            "برداشت: 123-800-1234567-1\n-1,850,000ريال\nمانده:640,212,900ريال\n6/14-11:20",
            BankMove.WITHDRAWAL,
            1_850_000,
            640_212_900,
            "5671",
        )
        check(
            "بانك سامان\nواريز مبلغ  120,000,000ريال\nبه  123-800-1234567-1\nمانده 905,330,214\n1405/6/9",
            BankMove.DEPOSIT,
            120_000_000,
            905_330_214,
            "5671",
        )
        check(
            "1234-567-12345678-0\n986,743-\n1403/10/27-8:23\nمانده:560,414",
            BankMove.WITHDRAWAL,
            986_743,
            560_414,
            "6780",
        )
        check(
            "بانک خاورمیانه\nبرداشت وجه از خودپرداز\n-2,010,000\n020/000012345\nمانده 215,700,410\n06/18",
            BankMove.WITHDRAWAL,
            2_010_000,
            215_700_410,
            "2345",
        )
        check(
            "برداشت 5,000,000 ریال\nمانده حساب 829-811-1234567-1 : 50,000,000 ریال",
            BankMove.WITHDRAWAL,
            5_000_000,
            50_000_000,
            "5671",
        )
    }

    @Test
    fun `the last word before the amount says which way it went`() {
        check(
            "کارت:1234\nبازپرداخت/واریز:20,000,000\nمانده:44,118,902",
            BankMove.DEPOSIT,
            20_000_000,
            44_118_902,
            "1234",
        )
        check(
            "پايا: 2,750,000+ حساب: 12345 مانده: 18,320,500 0511 - 10:22",
            BankMove.DEPOSIT,
            2_750_000,
            18_320_500,
            "2345",
        )
        check(
            "بانک رفاه\nحساب1234567\nکارت-1,250,000\nمانده414,652,330",
            BankMove.WITHDRAWAL,
            1_250_000,
            414_652_330,
            "4567",
        )
        check(
            "بانک سپه\nپرداخت گروهي\nحساب:1234567890123\nمبلغ:15,023,744\nمانده:91,179,395",
            BankMove.DEPOSIT,
            15_023_744,
            91_179_395,
            "0123",
        )
        check(
            "بلو\nسارا عزیز، 21,800 ریال بابت شارژ 09120000000 از حساب شما پرید.\n" +
                "البته 78,200 ریال هم رند شده و در باکس سفر نشست.\nموجودی: 217,931 ریال",
            BankMove.WITHDRAWAL,
            21_800,
            217_931,
            "",
        )
        check(
            "بلو\nسارا عزیز، 441,653 ریال بابت معرفی بلو در حساب نشست.\nموجودی: 959,939 ریال",
            BankMove.DEPOSIT,
            441_653,
            959_939,
            "",
        )
    }

    @Test
    fun `a balance that is hidden, owed or in a box is not the account's`() {
        check(
            "بانک خاورمیانه\nخرید با کارت 1234\n-6,800,000\n0**/********5\nمانده **********\n06/21",
            BankMove.WITHDRAWAL,
            6_800_000,
            null,
            "1234",
        )
        check(
            "*بانک ملت*\nحساب1234567890\nبرداشت500,000\nمانده بدهی 2,400,000,000",
            BankMove.WITHDRAWAL,
            500_000,
            null,
            "7890",
        )
        check(
            "بلو\nسارا عزیز، مبلغ 435,956 ریال از باکس سفر به حساب شما نشست.\n" +
                "موجودی باکس سفر شما: 7 ریال\nموجودی حساب: 853,734 ریال",
            BankMove.DEPOSIT,
            435_956,
            853_734,
            "",
        )
    }

    @Test
    fun `the other side's card is not the account`() {
        check(
            "بانک خاورمیانه\nانتقال از اینترنت بانک از کارت 4417\n+3,500,000\nمانده **********",
            BankMove.DEPOSIT,
            3_500_000,
            null,
            "",
        )
        check(
            "بانک خاورمیانه\nانتقال از اینترنت بانک به\nکارت 8820\n-4,200,000\nمانده **********",
            BankMove.WITHDRAWAL,
            4_200_000,
            null,
            "",
        )
        check(
            "انتقال مبلغ 1,000,000 ریال از حساب 0101234567890 به حساب 0109876543210\nمانده 5,000,000 ریال",
            BankMove.WITHDRAWAL,
            1_000_000,
            5_000_000,
            "7890",
        )
    }

    @Test
    fun `a card is told from an account`() {
        fun isCard(line: String) = checkNotNull(parseBankSms("برداشت:500,000\n$line\nمانده:1,234,567")).isCard
        assertEquals(true, isCard("کارت:1234"))
        assertEquals(true, isCard("کارت: 6037****4321"))
        assertEquals(true, isCard("از: 6037990000000006"))
        assertEquals(false, isCard("از: 6037990000000007"))
        assertEquals(false, isCard("حساب:0123456789"))
        assertEquals(false, isCard("1234.567.89012345.1"))
    }

    @Test
    fun `ads, codes and talk are not transactions`() {
        listOf(
            "خرید 500,000 تومان، 20 درصد تخفیف بگیرید",
            "رمز پویا: 123456\nمبلغ: 2,500,000 ریال\nکارت: 6037****4321",
            "سلام، پول رو واریز کردم",
            "مانده حساب 1,250,000",
            "مانده حساب 1250000",
            "مانده حساب شما: 9,000,000 ریال",
            "مشتری گرامی بانک سپه؛ مبلغ 660,000 ریال بابت پیامک از حساب 1234567890123 شما برداشت میشود.",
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

    @Test
    fun `a bank is named by its sender, its name or its site`() {
        assertEquals(Bank.KARAFARIN, Bank.of("B.Karafarin", "شعبه کارت"))
        assertEquals(Bank.MELLI, Bank.of("9830009417", "بانك ملي\nانتقال:8,000,000+"))
        assertEquals(Bank.KESHAVARZI, Bank.of("+989999944444", "خريد500,000\nbki. ir"))
        assertEquals(Bank.BLU, Bank.of("+989999987641", "بلو\nواریز پول"))
        assertEquals(Bank.MELLI, Bank.of("KESHAVARZ", "*بانک ملّی ایران*\nمبلغ: 5,000- ریال"))
        assertEquals(Bank.MELLAT, Bank.of("6104", "ملت\n\nحساب1234567\n\nبرداشت7,350,000"))
        assertEquals(Bank.TOSEE_SADERAT, Bank.of("", "بانک توسعه صادرات ایران"))
        assertNull(Bank.of("+989120000000", "سلام، بلوز آبی رو بیار"))
        assertNull(Bank.of("", "بانک دیجیتال ما، در همه‌ی شعبه های بانک"))
    }

    @Test
    fun `a sender that writes no name is known by its number, however it is written`() {
        val saderat = "پايا: 2,750,000+ حساب: 12345 مانده: 18,320,500"
        listOf("+98 983 000 9419", "9830009419", "+9830009419", "009830009419", "98700719").forEach {
            assertEquals(it, Bank.SADERAT, Bank.of(it, saderat))
        }
        assertEquals(Bank.SAMAN, Bank.of("0999 992 0000", "برداشت مبلغ 5,000,000"))
        assertEquals(Bank.MELLI, Bank.of("9830009417", "انتقال به بانک ملت:8,000,000-"))
        assertNull(Bank.of("+989121009417", saderat))
        assertNull(Bank.ofSender(""))
    }

    @Test
    fun `every sender's number is one bank's`() {
        val numbers = Bank.entries.flatMap { it.numbers }.filter { it.isNotEmpty() }
        assertEquals(numbers.distinct(), numbers)
    }
}
