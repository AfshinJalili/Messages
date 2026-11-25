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
