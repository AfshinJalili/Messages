package com.afsh.messages

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.BLOCK_REASON_RULE
import com.afsh.messages.helpers.FilterVerdict
import com.afsh.messages.helpers.IncomingSpamClassifier
import com.afsh.messages.helpers.RuleBasedFilter
import com.afsh.messages.helpers.SpamPatternGroup
import com.afsh.messages.helpers.SpamPatterns
import com.afsh.messages.models.spamWhy
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What the classifier needs the platform for: the rule filter's verdict reaches only senders the contact lookup
 * does not know, which needs the contacts provider, and edited patterns are stored as org.json. The rest is tested
 * on the JVM (SpamClassifierTest). Runs against throwaway preferences; the app's real settings are untouched.
 */
@RunWith(AndroidJUnit4::class)
class SpamClassifierChecks {
    private val prefs = IsolatedPreferences("spam-classifier-checks")
    private val context = prefs.context

    @After
    fun clear() = prefs.clear()

    @Test
    fun marketingFromAnUnknownSenderGoesToSpamUntilTheFilterIsOff() {
        val marketing = "جشنواره تخفیف 1403 لغو11"
        check(IncomingSpamClassifier.silenceReason(context, "SHOP", marketing) == BLOCK_REASON_RULE) { "The default must block marketing" }
        context.config.ruleFilterEnabled = false
        check(IncomingSpamClassifier.silenceReason(context, "SHOP", marketing) == null) { "Turning the filter off must let it through" }
    }

    @Test
    fun editedPatternsPersistAndDriveTheVerdict() {
        context.config.ruleFilterEnabled = true
        // One edited word plus a link goes to Spam; neither alone does.
        val body = "جلسه هماهنگی امروز example.ir/x"
        check(RuleBasedFilter.explain(context, body).verdict == FilterVerdict.NO_VERDICT)
        context.config.spamPatterns = context.config.spamPatterns.with(SpamPatternGroup.MARKETING, listOf("جلسه هماهنگی"))
        check(context.config.spamPatterns[SpamPatternGroup.MARKETING] == listOf("جلسه هماهنگی"))
        check(context.config.spamPatterns[SpamPatternGroup.LINKS] == SpamPatterns.DEFAULT[SpamPatternGroup.LINKS])
        check(RuleBasedFilter.explain(context, body).verdict == FilterVerdict.BLOCK)
        check(context.spamWhy(BLOCK_REASON_RULE, "SHOP", "hello").stale) { "No match now must read as stale" }
        context.config.spamPatterns = SpamPatterns.DEFAULT
        check(context.config.spamPatterns == SpamPatterns.DEFAULT)
    }
}
