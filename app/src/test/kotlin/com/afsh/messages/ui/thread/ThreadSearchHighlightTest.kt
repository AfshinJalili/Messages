package com.afsh.messages.ui.thread

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.afsh.messages.helpers.containsSearchQuery
import com.afsh.messages.helpers.findSearchRanges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadSearchHighlightTest {
    private val matchStyle = SpanStyle(background = Color.Green)
    private val activeStyle = SpanStyle(background = Color.Blue)

    @Test
    fun `finds case-insensitive and Persian-Arabic normalized ranges`() {
        assertEquals(listOf(0..4, 10..14), findSearchRanges("Hello and HELLO!", "hello"))
        assertEquals(listOf(0..3, 5..8), findSearchRanges("كتاب کتاب", "کتاب"))
        assertEquals(listOf(0..2), findSearchRanges("علي!", "علی"))
        assertTrue(findSearchRanges("Hello", "   ").isEmpty())
        assertTrue("كتاب".containsSearchQuery("کتاب"))
        assertFalse("Hello".containsSearchQuery("   "))
    }

    @Test
    fun `highlights active first match differently on the focused bubble`() {
        val base = AnnotatedString("park near the park")
        val focused = highlightSearchMatches(base, "park", matchStyle, activeStyle, activeBubble = true)
        assertEquals(2, focused.spanStyles.size)
        assertEquals(activeStyle, focused.spanStyles[0].item)
        assertEquals(0, focused.spanStyles[0].start)
        assertEquals(4, focused.spanStyles[0].end)
        assertEquals(matchStyle, focused.spanStyles[1].item)

        val unfocused = highlightSearchMatches(base, "park", matchStyle, activeStyle, activeBubble = false)
        assertEquals(2, unfocused.spanStyles.size)
        assertEquals(matchStyle, unfocused.spanStyles[0].item)
        assertEquals(matchStyle, unfocused.spanStyles[1].item)
    }

    @Test
    fun `state holder tracks match count and steps both directions with wrap`() {
        val host = object : ThreadStateHolder.Host {
            override fun onEvent(event: ThreadEvent) = Unit
            override fun onComposerEvent(event: ComposerEvent) = Unit
            override fun onPeopleEvent(event: PeopleEvent) = Unit
            override fun hideKeyboard() = Unit
            override fun viewportChanged() = Unit
            override fun backEnabledChanged(enabled: Boolean) = Unit
            override fun simChosen(subscriptionId: Int) = Unit
            override fun isMms(text: String, hasAttachments: Boolean) = false
            override fun smsLength(text: String): Pair<Int, Int>? = null
        }
        val holder = ThreadStateHolder(host)
        val matches = listOf(message(3), message(2), message(1))

        assertEquals(3L, holder.applySearchResults("hi", matches)?.id)
        assertEquals(0, holder.ui.search.currentIndex)
        assertEquals(3, holder.ui.search.total)
        assertTrue(holder.ui.search.searched)

        assertEquals(2L, holder.stepActiveSearch(SearchDirection.OLDER)?.id)
        assertEquals(1, holder.ui.search.currentIndex)

        assertEquals(3L, holder.stepActiveSearch(SearchDirection.NEWER)?.id)
        assertEquals(0, holder.ui.search.currentIndex)

        assertEquals(1L, holder.stepActiveSearch(SearchDirection.NEWER)?.id)
        assertEquals(2, holder.ui.search.currentIndex)

        holder.onEvent(ThreadEvent.SearchChanged)
        assertEquals(0, holder.ui.search.total)
        assertNull(holder.ui.search.activeKey)
    }
}
