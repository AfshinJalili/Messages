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
    }
}
