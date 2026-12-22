package com.afsh.messages.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

/** The one-time code a message offers to copy: only after a code word, and only when there is exactly one. */
class OtpCodeTest {
    private fun code(body: String) = body.extractOtpCode()

    @Test
    fun `a code follows its code word`() {
        assertEquals("123456", code("Your verification code is 123456"))
        assertEquals("45678", code("کد تایید شما 45678 است"))
        assertEquals("9012", code("OTP: 9012, do not share"))
        assertEquals("6543210", code("انتقال به 123456*7890 مبلغ 900,000 رمز 6543210"))
        assertEquals("6543210", code("رمز 6543210 حساب 123456*7890"))
        assertEquals("007890", code("Amount 4500 verification code 007890"))
        assertEquals("007890", code("OTP: 007890, do not share"))
    }

    @Test
    fun `Persian and Arabic digits are kept as written`() {
        assertEquals("۰۰۷۸۹۰", code("کد تایید شما ۰۰۷۸۹۰ است"))
        assertEquals("٠٠٧٨٩٠", code("OTP: ٠٠٧٨٩٠"))
    }

    @Test
    fun `Persian services name the code in many ways`() {
        mapOf(
            "رمز پویا: 123456\nمبلغ: 2,500,000 ریال" to "123456",
            "رمز پویا 98765432 برای خرید" to "98765432",
            "رمز دوم پویا: 445566" to "445566",
            "کد ورود: 4821" to "4821",
            "کد ورود شما: 48213" to "48213",
            "کد فعالسازی: 55667" to "55667",
            "کد فعال سازی شما 55667" to "55667",
            "کد فعال\u200cسازی: 55667" to "55667",
            "کد احراز هویت شما: 778899" to "778899",
            "کد امنیتی: ۱۲۳۴۵" to "۱۲۳۴۵",
            "کد ورود به اسنپ: 90817" to "90817",
            "کد تایید برای ورود به حساب: 90817" to "90817",
        ).forEach { (body, expected) -> assertEquals(body, expected, code(body)) }
    }

    @Test
    fun `a code may come before its word`() {
        assertEquals("123456", code("123456 is your WhatsApp code"))
        assertEquals("123456", code("G-123456 is your Google verification code."))
        assertEquals("482913", code("Use 482913 to sign in to your account"))
        assertEquals("482913", code("482913 is your code. Enter code 482913 to continue"))
    }

    @Test
    fun `other numbers after code-like words are not codes`() {
        listOf(
            "کد ملی 0012345678", "کد پستی: 1234567890", "کد تخفیف 50 درصدی", "کد رهگیری: 12345678901234",
            "123456 is your order", "Use 2030 for the meeting", "رمز ورود را به کسی ندهید 1500",
        ).forEach { assertEquals(it, null, code(it)) }
    }

    @Test
    fun `a bare number is not a code`() {
        // Keyword-gated: a bare number must not produce a Copy chip.
        listOf("See you at 2030", "Your order 12345678901 has shipped", "Balance is 4500").forEach { assertEquals(it, null, code(it)) }
    }

    @Test
    fun `long, short, glued, grouped or competing numbers are not codes`() {
        listOf(
            // Digit runs longer than 8 are account or order numbers, not codes.
            "code 123456789012",
            "pin 123",
            "رمز صادر نشد حساب 123456*7890",
            "Your pincode address is 123456",
            "OTP 123456 or OTP 654321",
            "OTP 123456 or 654321",
            "رمز 123456 یا 654321",
            "code 1234,567",
            "code 1234, 5678",
            "code 2026-09-30",
            "رمز 123456*7890",
            "code 1234abcd",
            "code 1234۵۶۷۸۹",
        ).forEach { assertEquals(it, null, code(it)) }
    }
}
