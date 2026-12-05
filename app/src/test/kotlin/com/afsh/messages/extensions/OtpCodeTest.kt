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
