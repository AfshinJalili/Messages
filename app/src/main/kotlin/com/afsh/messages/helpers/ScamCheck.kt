package com.afsh.messages.helpers

import androidx.annotation.StringRes
import com.afsh.commons.extensions.canonicalNumber
import com.afsh.messages.R

/** Why a message looks like a scam, in the order they matter. */
enum class ScamSign(@StringRes val reason: Int) {
    /** A link that installs an app: how SMS malware spreads, from friends' phones too. */
    APP_FILE(R.string.scam_app_file),
    /** A court or police notice from a personal number, or with a strange link: the real ones come from ADLIRAN. */
    COURT(R.string.scam_court),
    /** A subsidy, parcel, fine or blocked account with a link, from a personal number or to an odd address. */
    OFFICIAL(R.string.scam_official),
}

private val LINK = Regex(
    """(?:https?://)?((?:[a-z0-9\-]+\.)+[a-z]{2,}|\d{1,3}(?:\.\d{1,3}){3})(?::\d+)?(/\S*)?""",
    RegexOption.IGNORE_CASE,
)
private val APP_LINK = Regex("""\.apk(?:\W|$)""", RegexOption.IGNORE_CASE)
/** Words of a court notice addressed to the reader, which ordinary talk about courts does not use. */
private val COURT_NOTICE = Regex("ابلاغیه|احضاریه|شکوائیه|سامانه\\s*(?:ی\\s*)?ثنا|شکایت\\S*\\s+علیه\\s+شما")
private val COURT_TOPIC = Regex("(?<!\\p{L})ثنا(?!\\p{L})|شکایت|دادگستری|دادسرا|قضایی")
private val OFFICIAL = Regex(
    "سهام\\s*عدالت|یارانه|کالابرگ|سبد\\s*معیشت|مرسوله|بسته\\s*(?:ی|‌ی)?\\s*پستی|" +
        "پلیس|جریمه|حساب\\s*شما|کارت\\s*شما|مسدود|وام\\s*فوری",
)
/** Services write from shorter numbers that begin the same way: "+98 9000 0601". */
private val IRANIAN_MOBILE = Regex("(?:\\+98|0)9\\d{9}")
private val INSTALL = Regex("نصب|دانلود\\s*(?:برنامه|اپلیکیشن|نرم)")

/**
 * Sites only the organisation itself can publish on, or well known enough that a link there is not the warning sign.
 */
private val TRUSTED = listOf(
    "gov.ir", "adliran.ir", "post.ir", "ac.ir", "police.ir", "mcls.ir", "sahamedalat.ir", "shaparak.ir", "bmi.ir",
    "bankmellat.ir",
    // Shops and carriers that remind of a late payment or a parcel, some from numbers that look personal.
    "tapsi.ir", "tapsi.cab", "tapsi.link", "snapp.ir", "snpy.ir", "snpshp.ir", "digikala.com", "irancell.ir", "mci.ir",
)

/** Endings and shorteners that hide where a link goes. */
private val ODD_ENDINGS = setOf(
    "xyz", "top", "click", "buzz", "cyou", "icu", "sbs", "cfd", "rest", "monster", "tk", "ml", "ga", "cf", "gq", "site",
)
private val SHORTENERS = setOf(
    "bit.ly", "tinyurl.com", "t.ly", "is.gd", "cutt.ly", "b2n.ir", "yun.ir", "rb.gy", "shorturl.at",
)

/** Works on the message alone, on the phone: nothing is looked up anywhere. */
object ScamCheck {
    /** Why [body] from [sender] looks like a scam, or null. Someone in contacts is only doubted over an app file. */
    fun sign(body: String, sender: String, savedContact: Boolean): ScamSign? {
        val links = LINK.findAll(body).toList()
        if (links.any { match ->
                val host = hostOf(match.value)
                APP_LINK.containsMatchIn(match.value) && (host == null || !isTrusted(host))
            }
        ) {
            return ScamSign.APP_FILE
        }
        if (savedContact) return null
        val strange = links.filterNot { match -> hostOf(match.value)?.let(::isTrusted) == true }
        val personal = isPersonalNumber(sender)
        // Shops, insurers and carriers write about fines and parcels all the time, with links of their own: an
        // unknown link alone is nearly always a false alarm.
        val suspicious = strange.isNotEmpty() && (personal || strange.any { isOddLink(it.value) })
        if (COURT_NOTICE.containsMatchIn(body) && (strange.isNotEmpty() || personal)) return ScamSign.COURT
        return if (suspicious) topicSign(body, personal) else null
    }

    private fun topicSign(body: String, personal: Boolean): ScamSign? =
        when {
            COURT_TOPIC.containsMatchIn(body) -> ScamSign.COURT
            INSTALL.containsMatchIn(body) && personal -> ScamSign.APP_FILE
            OFFICIAL.containsMatchIn(body) -> ScamSign.OFFICIAL
            else -> null
        }

    /** Whether [url] should be asked about before it opens: its address is odd, hidden, or an app file. */
    fun isOddLink(url: String): Boolean {
        val host = hostOf(url) ?: return false
        return APP_LINK.containsMatchIn(url) ||
            host.all { it.isDigit() || it == '.' } ||
            host.startsWith("xn--") || ".xn--" in host ||
            host in SHORTENERS ||
            host.substringAfterLast('.') in ODD_ENDINGS
    }

    /** The site [url] really opens, without www. */
    fun hostOf(url: String): String? {
        val afterScheme = url.substringAfter("://")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPart = authority.substringAfterLast('@')
        return LINK.find(hostPart)?.groupValues?.get(1)?.lowercase(java.util.Locale.ROOT)?.removePrefix("www.")
    }

    private fun isTrusted(host: String) =
        host.lowercase(java.util.Locale.ROOT).let { name -> TRUSTED.any { name == it || name.endsWith(".$it") } }

    /** An Iranian mobile, or any full number abroad: no court, bank or ministry texts from one. */
    private fun isPersonalNumber(sender: String): Boolean {
        val number = sender.canonicalNumber() ?: return false
        val foreign = number.startsWith("+") && !number.startsWith("+98")
        return foreign || IRANIAN_MOBILE.matches(number)
    }
}
