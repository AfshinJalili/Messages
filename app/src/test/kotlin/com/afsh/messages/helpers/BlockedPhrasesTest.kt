package com.afsh.messages.helpers

import com.afsh.messages.extensions.config
import com.afsh.messages.receivers.PreferencesContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Blocked phrases: storage and matching through [containsBlockedPhrase] and [blockedPhraseMatches]. */
class BlockedPhrasesTest {
    private val context = PreferencesContext()

    @Test
    fun `a blank phrase is never stored`() {
        context.config.addBlockedKeyword("")
        context.config.addBlockedKeyword("   ")
        assertTrue(context.config.blockedKeywords.isEmpty())
    }

    @Test
    fun `a phrase already blocked in another case is not stored again`() {
        context.config.addBlockedKeyword("Prize")
        context.config.addBlockedKeyword(" prize ")
        assertEquals(setOf("Prize"), context.config.blockedKeywords)
    }

    @Test
    fun `a blank phrase that is already stored catches nothing`() {
        context.config.blockedKeywords = setOf("", "  ")
        assertFalse(containsBlockedPhrase(context.config.blockedKeywords, "Hi, see you at 8"))
        assertTrue(blockedPhraseMatches(context.config.blockedKeywords, "Hi, see you at 8").isEmpty())
    }

    private fun matchedText(phrase: String, body: String) = blockedPhraseMatches(listOf(phrase), body).map { body.substring(it) }

    @Test
    fun `a phrase matches ignoring case`() {
        assertTrue(containsBlockedPhrase(listOf("free prize"), "Claim your FREE PRIZE now"))
        assertFalse(containsBlockedPhrase(listOf("free prize"), "Nothing to see here"))
    }

    @Test
    fun `an empty phrase never matches`() {
        assertFalse(containsBlockedPhrase(listOf(""), "Anything at all"))
        assertEquals(emptyList<IntRange>(), blockedPhraseMatches(listOf(""), "Anything at all"))
    }

    @Test
    fun `matches report every occurrence in the original body`() {
        val body = "Sale! Big sale today"
        assertEquals(listOf(0..3, 10..13), blockedPhraseMatches(listOf("sale"), body))
    }

    @Test
    fun `a phrase matches the same words written with other digits or letter forms`() {
        assertEquals(listOf("لغو۱۱"), matchedText("لغو11", "حراج بزرگ\nلغو۱۱"))
        assertEquals(listOf("كيش"), matchedText("کیش", "سفر به كيش ايرلاين"))
        assertEquals(listOf("LOTTERY"), matchedText("lottery", "WIN THE LOTTERY"))
    }

    @Test
    fun `a phrase matches through bidi isolates and embeddings`() {
        // Apps wrap numbers in FSI…PDI (U+2068, U+2069) or LRE…PDF (U+202A, U+202C).
        assertEquals(listOf("لغو\u206811\u2069"), matchedText("لغو11", "حراج\nلغو\u206811\u2069"))
        assertEquals(listOf("لغو\u202A11\u202C"), matchedText("لغو11", "حراج\nلغو\u202A11\u202C"))
    }

    @Test
    fun `the highlight covers a phrase stretched with tatweel`() {
        assertEquals(listOf("تـخـفـیـف"), matchedText("تخفیف", "۵۰ درصد تـخـفـیـف"))
    }

    @Test
    fun `the highlight keeps a diacritic with its letter`() {
        assertEquals(listOf("جشنِ"), matchedText("جشن", "جشنِ بزرگ"))
    }

    @Test
    fun `a blocked phrase in Persian digits silences the message`() {
        context.config.blockedKeywords = setOf("لغو11")
        assertEquals(
            BLOCK_REASON_KEYWORD,
            IncomingSpamClassifier.silenceReason(context, "+989121234567", "حراج بزرگ\nلغو۱۱"),
        )
    }
}

class BlockedPhraseSpacingTest {

    private fun blocks(phrase: String, body: String) = containsBlockedPhrase(listOf(phrase), body)

    @Test
    fun `words of a phrase match with any gap or none`() {
        listOf("Black Friday deals", "BlackFriday deals", "black-friday", "black_friday", "Black   Friday", "Black\nFriday")
            .forEach { assertTrue(it, blocks("Black Friday", it)) }
    }

    @Test
    fun `a Persian phrase matches with a joiner, a space or nothing between its words`() {
        listOf("بلک فرایدی", "بلک‌فرایدی", "بلکفرایدی", "بلک  فرایدی").forEach { assertTrue(it, blocks("بلک فرایدی", it)) }
        // A joiner typed in the phrase is a word gap too.
        assertTrue(blocks("بلک‌فرایدی", "حراج بلک فرایدی"))
    }

    @Test
    fun `Arabic Yeh and Kaf and Persian digits match their Persian and ASCII forms`() {
        assertTrue(blocks("بلک فرایدی", "بلك فرايدي"))
        assertTrue(blocks("۵۰ درصد", "50 درصد تخفیف"))
    }

    @Test
    fun `a one-word phrase is not loosened`() {
        assertFalse(blocks("BlackFriday", "Black Friday"))
        assertFalse(blocks("sale", "s ale"))
    }

    @Test
    fun `words must stay in order and next to each other`() {
        assertFalse(blocks("Black Friday", "Friday Black"))
        assertFalse(blocks("Black Friday", "Black cat on Friday"))
    }

    @Test
    fun `regex characters in a phrase are plain text`() {
        assertTrue(blocks("50% off (today)", "Get 50% off (today)!"))
        assertFalse(blocks("a.b", "axb"))
    }

    @Test
    fun `a phrase of only separators never matches`() {
        assertFalse(blocks(" - ", "a - b"))
    }

    @Test
    fun `ranges cover the gap and index the original body`() {
        val body = "Hi! بلک‌فرایدی is here"
        val range = blockedPhraseMatches(listOf("بلک فرایدی"), body).single()
        assertEquals("بلک‌فرایدی", body.substring(range))
    }
}
