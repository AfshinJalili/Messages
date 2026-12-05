package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamTextScorerTest {

    private fun keys(body: String) = SpamTextScorer.features(foldSpamText(body)).map { it.key }

    @Test
    fun featuresNameTokensPairsSitesAndShape() {
        val keys = keys("تخفیف ویژه! https://l.mrbl.it/x کد 123456 🎉")
        listOf(
            "w:تخفیف", "w:ویژه", "w:!", "w:<url>", "w:کد", "w:<n5>", "w:<emo>", "w:🎉",
            "b:تخفیف ویژه", "b:ویژه !", "b:! <url>", "b:<n5> <emo>",
            "h:mrbl.it", "nurl:1", "lines:0", "len:1", "script:fa",
        ).forEach { assertTrue("missing $it in $keys", it in keys) }
        assertEquals("features are distinct", keys.size, keys.toSet().size)
    }

    @Test
    fun numbersAreBucketedByDigitCount() {
        val keys = keys("12 1,500,000 09121234567 4821")
        assertTrue("w:<n>" in keys)
        assertTrue("an amount with separators is one number", "w:<n5>" in keys)
        assertTrue("w:<n9>" in keys)
    }

    @Test
    fun foldedSpellingsGiveTheSameFeatures() {
        assertEquals(keys("تخفیف ویژه"), keys("تـخـفـیـف وِیژه"))
        assertEquals(keys("کد ۱۲۳۴۵"), keys("كد 12345"))
    }

    @Test
    fun highlightsPointIntoTheBodyAsReceived() {
        val body = "🎉 جشنواره بزرگ تـخـفـیـف تا ۷۰٪ فقط امروز! خرید: https://shop.example.ir/sale\nلغو11"
        val text = foldSpamText(body)
        val matches = checkNotNull(SpamTextScorer.matchIfSpam(text)) { "not spam: $body" }
        assertTrue(matches.isNotEmpty())
        matches.forEach { match ->
            val words = body.substring(match.range)
            assertTrue("blank highlight", words.isNotBlank())
            assertTrue("لغو must never be a reason: $words", "لغو" !in words)
        }
        assertTrue(
            "the stretched word is highlighted as written",
            matches.any { body.substring(it.range).contains("تـخـفـیـف") },
        )
    }

    @Test
    fun ordinaryMessagesStayInTheInbox() {
        listOf(
            "سلام، فردا ساعت ۵ میام دنبالت",
            "Are we still on for lunch tomorrow?",
            "مرسوله شما با کد رهگیری 1234567890 تحویل پست شد",
        ).forEach { assertNull(it, SpamTextScorer.matchIfSpam(foldSpamText(it))) }
    }

    @Test
    fun editedPatternsExampleIsUndecidedByDefault() {
        // SpamClassifierChecks.editedPatternsPersistAndDriveTheVerdict relies on this.
        val body = "جلسه هماهنگی امروز example.ir/x"
        assertEquals(FilterVerdict.NO_VERDICT, RuleBasedFilter.explain(SpamPatterns.DEFAULT, body).verdict)
    }
}
