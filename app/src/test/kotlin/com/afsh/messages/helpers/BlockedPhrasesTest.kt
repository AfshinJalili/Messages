package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Blocked-phrase matching through [containsBlockedPhrase] and [blockedPhraseMatches]. */
class BlockedPhrasesTest {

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
