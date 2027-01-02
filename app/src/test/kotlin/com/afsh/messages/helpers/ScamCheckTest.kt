package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamCheckTest {
    private fun sign(
        body: String,
        sender: String = "+989121234567",
        saved: Boolean = false,
    ) = ScamCheck.sign(body, sender, saved)

    @Test
    fun `court notices are doubted from a personal number or with a strange link`() {
        assertEquals(ScamSign.COURT, sign("ابلاغیه جدید در سامانه ثنا ثبت شد: http://adliran-sana.xyz/a"))
        assertEquals(ScamSign.COURT, sign("شکایتی علیه شما ثبت شده، فورا تماس بگیرید"))
        assertEquals(ScamSign.COURT, sign("ابلاغیه الکترونیک: https://sana-ir.top", sender = "SANA"))
        assertNull(sign("سلام ثنا جون، فردا میای؟"))
        assertNull(sign("فرصت استثنایی برای خرید: example.ir/sim"))
        assertNull(sign("باید برم دادگستری، شکایتم رو پیگیری کنم"))
        assertNull(sign("ابلاغیه شماره 1405 برای شما صادر شد. سامانه ثنا", sender = "ADLIRAN"))
    }

    @Test
    fun `official topics are doubted only with a link that is not theirs`() {
        assertEquals(ScamSign.OFFICIAL, sign("یارانه شما قطع شد، برای ثبت نام: yarane-sabt.click"))
        assertEquals(ScamSign.OFFICIAL, sign("مرسوله شما تحویل نشد post-ir.site/x", sender = "2000123"))
        assertNull(sign("کالابرگ شما شارژ شد. my.gov.ir", sender = "HEMAYAT"))
        assertNull(sign("مرسوله شما تحویل شد. رهگیری: tracking.post.ir", sender = "POST"))
        assertNull(sign("یارانه این ماه واریز شد"))
    }

    @Test
    fun `services remind of fines and parcels with links of their own`() {
        listOf(
            "تپسی: یادآوری تسویه اعتبار\nتسویه بدون جریمه تا 7 دی\n" +
                "پرداخت:\nhttps://app.tapsi.cab/products/bnpl" to "98200096993",
            "برای جلوگیری از جریمه‌ی دیرکرد، حسابتان را تسویه کنید: l.snpy.ir/abc" to "+989980000000",
            "عوارض آزادراه را پیش از جریمه پرداخت کنید: https://itoll.com/x" to "50004175",
            "برای جلوگیری از جریمه دیرکرد، کیف پول را شارژ کنید: shop.example.ir" to "+9890000601",
            "نسل جدید ایرانسل من: https://cdn-ngmy.irancell.ir/app/MyIrancell.apk" to "MyIrancell",
            "مرسوله شما تحویل پست شد. رهگیری: https://mahex.com/t/1" to "+9810009696",
            "برای پیگیری شکایت خود به app.ozone.ir بروید" to "985000392",
        ).forEach { (body, sender) -> assertNull(body, sign(body, sender)) }
        // The same words are still doubted from a person's number, or with a hidden address.
        assertEquals(ScamSign.OFFICIAL, sign("جریمه خود را پرداخت کنید: rahvar-pay.ir"))
        assertEquals(ScamSign.OFFICIAL, sign("مرسوله شما برگشت خورد: https://bit.ly/3x", sender = "2000123"))
    }

    @Test
    fun `an app file is doubted from anyone`() {
        assertEquals(ScamSign.APP_FILE, sign("عکس‌های عروسی رو ببین http://1.2.3.4/pic.apk", saved = true))
        assertEquals(ScamSign.APP_FILE, sign("برای مشاهده نصب کنید: http://app-dl.ir/x"))
    }

    @Test
    fun `ordinary links from people and shops are left alone`() {
        assertNull(sign("ببین این چه خوبه https://www.aparat.com/v/abc"))
        assertNull(sign("تخفیف زمستانه دیجی‌کالا digikala.com/winter", sender = "Digikala"))
        assertNull(sign("شکایتم رو ثبت کردم، لینکش اینه sana-help.xyz", saved = true))
    }

    @Test
    fun `odd addresses are asked about before they open`() {
        listOf(
            "http://a.xyz",
            "https://bit.ly/3x",
            "http://185.10.20.30/x",
            "http://xn--mgba.com",
            "https://site.ir/a.apk",
        )
            .forEach { assertTrue(it, ScamCheck.isOddLink(it)) }
        listOf(
            "https://www.digikala.com",
            "http://my.gov.ir/a",
            "mailto:ali@example.com",
        ).forEach { assertFalse(it, ScamCheck.isOddLink(it)) }
        assertEquals("evil.top", ScamCheck.hostOf("https://www.bank.ir@evil.top/login"))
        assertEquals("evil.com", ScamCheck.hostOf("https://evil.com/?x=a@gov.ir"))
        assertEquals("evil.com", ScamCheck.hostOf("https://evil.com/a@gov.ir"))
        assertEquals("evil.com", ScamCheck.hostOf("https://evil.com#a@gov.ir"))
        assertEquals(ScamSign.APP_FILE, sign("نصب کنید https://evil.com/a.apk?x=a@gov.ir", saved = true))
    }
}
