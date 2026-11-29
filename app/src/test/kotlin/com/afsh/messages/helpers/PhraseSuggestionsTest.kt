package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseSuggestionsTest {

    @Test
    fun `a suggestion an existing phrase already catches is not offered`() {
        val available = availablePhraseSuggestions(listOf("حراج"))
        val sales = available.getValue(PhraseTopic.SALES)
        assertFalse(sales.contains("حراج"))
        assertFalse(sales.contains("حراج یلدا"))
        assertTrue(sales.contains("بلک فرایدی"))
    }

    @Test
    fun `spacing and case do not make a blocked phrase look new`() {
        val sales = availablePhraseSuggestions(listOf("BLACKFRIDAY", "بلک‌فرایدی")).getValue(PhraseTopic.SALES)
        assertFalse(sales.contains("بلک فرایدی"))
        // A one-word phrase is not loosened, so "BLACKFRIDAY" does not catch "Black Friday".
        assertTrue(sales.contains("Black Friday"))
    }

    @Test
    fun `a topic with nothing left is dropped`() {
        val all = PHRASE_SUGGESTIONS.getValue(PhraseTopic.LOANS)
        assertFalse(availablePhraseSuggestions(all).containsKey(PhraseTopic.LOANS))
    }

    @Test
    fun `featured takes the first of each topic in turn`() {
        val featured = featuredPhraseSuggestions(PHRASE_SUGGESTIONS)
        assertEquals(PHRASE_SUGGESTIONS.values.map { it.first() }, featured)
        assertEquals(listOf("a", "c", "b"), featuredPhraseSuggestions(mapOf(PhraseTopic.SALES to listOf("a", "b"), PhraseTopic.ADS to listOf("c")), limit = 3))
    }

    @Test
    fun `no suggestion is a single common word`() {
        // Phrases apply to contacts too, so each one must be specific to promotions.
        val tooCommon = setOf("off", "sale", "free", "بت", "لغو11", "لغو۱۱")
        PHRASE_SUGGESTIONS.values.flatten().forEach { assertFalse(it, it.lowercase() in tooCommon) }
    }
}
