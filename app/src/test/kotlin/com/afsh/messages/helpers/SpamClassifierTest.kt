package com.afsh.messages.helpers

import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.models.spamWhy
import com.afsh.messages.receivers.PreferencesContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The user's sender and phrase rules, one-time codes and the rule filter's settings, through
 * [IncomingSpamClassifier] on in-memory settings.
 *
 * On the JVM the contact lookup that follows those rules cannot run, and the classifier takes every sender it
 * reaches as a contact (no Spam). So a test here expects null only where a rule above that lookup decides, and the
 * rule filter's verdict for unknown senders is checked on a device, in SpamClassifierChecks. So is storing edited
 * patterns, which Config writes as org.json, a stub on the JVM.
 */
class SpamClassifierTest {
    private val context = PreferencesContext()

    private fun reason(address: String, body: String = "hello") = IncomingSpamClassifier.silenceReason(context, address, body)

    @Test
    fun `blocked phrases keep newest first`() {
        val config = context.config
        // Phrases saved before there was an order read alphabetically, then move to the ordered list.
        context.preferences.edit().putStringSet(BLOCKED_KEYWORDS, mutableSetOf("zebra", "Apple", "mango")).commit()
        assertEquals(listOf("Apple", "mango", "zebra"), config.blockedKeywords.toList())

        config.addBlockedKeyword("new")
        assertEquals(listOf("new", "Apple", "mango", "zebra"), config.blockedKeywords.toList())
        config.addBlockedKeyword("mango")
        assertEquals("Re-adding must not move it", listOf("new", "Apple", "mango", "zebra"), config.blockedKeywords.toList())
        config.replaceBlockedKeyword("Apple", "Aple")
        assertEquals("An edit keeps its place", listOf("new", "Aple", "mango", "zebra"), config.blockedKeywords.toList())
        config.removeBlockedKeyword("new")
        assertEquals(listOf("Aple", "mango", "zebra"), config.blockedKeywords.toList())
        assertFalse("The old set must be gone after a write", context.preferences.contains(BLOCKED_KEYWORDS))
    }

    @Test
    fun `an allowed sender beats a blocked phrase`() {
        context.config.blockedKeywords = hashSetOf("prize")
        assertEquals(BLOCK_REASON_KEYWORD, reason("+15550100777", "win a prize"))
        context.config.addAllowedNumber("5550100777")
        assertNull("Never spam must win over a keyword", reason("+15550100777", "win a prize"))
    }

    @Test
    fun `a blocked sender goes to Spam and allowing it unblocks it`() {
        context.config.addSpamNumber("+15550100778")
        assertEquals("A blocked number must match in any format", BLOCK_REASON_NUMBER, reason("5550100778"))
        assertNull("Other numbers must not be blocked", reason("5550100779"))

        context.config.addAllowedNumber("5550100778")
        assertNull("Allowing a sender must unblock it", reason("+15550100778"))
        assertTrue(context.config.spamNumbers.isEmpty())

        context.config.addSpamNumber("5550100778")
        assertEquals("Blocking again must win over the earlier allow", BLOCK_REASON_NUMBER, reason("+15550100778"))
        assertTrue(context.config.allowedNumbers.isEmpty())
    }

    @Test
    fun `sender names match exactly`() {
        context.config.addSpamNumber("HAMRAH_AVAL")
        assertEquals(BLOCK_REASON_NUMBER, reason("HAMRAH_AVAL"))
        assertNull("A blocked sender name must not match other names", reason("MCI Simcard"))
    }

    @Test
    fun `the rule filter is on until the user turns it off`() {
        val marketing = "جشنواره تخفیف 1403 لغو11"
        assertTrue("A fresh install must filter ads", context.config.ruleFilterEnabled)
        assertEquals("The default must block marketing", FilterVerdict.BLOCK, RuleBasedFilter.evaluate(context, marketing))
        context.config.ruleFilterEnabled = false
        assertFalse("An explicit off must be kept", context.config.ruleFilterEnabled)
        assertEquals(FilterVerdict.NO_VERDICT, RuleBasedFilter.evaluate(context, marketing))
    }

    @Test
    fun `one-time codes are never rule spam`() {
        context.config.ruleFilterEnabled = true
        listOf(
            "کد تایید شما: 12345\nدیجی‌کالا\nلغو11",
            "رمز یک‌بار مصرف: ۴۵۶۷۸۹ بانک ملت",
            "Your verification code is 482913. https://example.com/help",
            "کد فعال‌سازی 5521\n@snapp.ir #5521",
        ).forEach { body ->
            val result = RuleBasedFilter.explain(context, body)
            assertEquals("Not a code: $body -> $result", FilterRule.ONE_TIME_CODE, result.rule)
            assertTrue("Not a code to the classifier: $body", IncomingSpamClassifier.isOneTimeCode(context, body))
        }
    }

    @Test
    fun `codes beat blocked phrases but not blocked senders`() {
        context.config.blockedKeywords = hashSetOf("لغو11")
        val code = "کد ورود شما 7788\nلغو11"
        assertNull("A blocked phrase caught a code", reason("+15550100780", code))
        assertEquals(BLOCK_REASON_KEYWORD, reason("+15550100780", "جشنواره\nلغو11"))
        context.config.addSpamNumber("+15550100780")
        assertEquals("A blocked sender must still win", BLOCK_REASON_NUMBER, reason("+15550100780", code))
    }

    @Test
    fun `marketing says why it went to Spam`() {
        val body = "جشنواره تخفیف 1403 لغو11"
        val why = context.spamWhy(BLOCK_REASON_RULE, "SHOP", body)
        assertEquals(R.string.spam_why_marketing, why.label)
        assertTrue("${why.matchedWords(body)}", why.matchedWords(body).containsAll(listOf("جشنواره", "تخفیف")))
        assertFalse("لغو must not be a Why match: ${why.matchedWords(body)}", why.matchedWords(body).any { it.contains("لغو") })
        assertFalse(why.stale)
    }

    @Test
    fun `an invalid pattern is reported`() {
        assertTrue(SpamPatterns.problem("(unclosed") is PatternProblem.Invalid)
        assertNull(SpamPatterns.problem("کد\\s*تایید"))
    }
}
