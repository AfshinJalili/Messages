package com.afsh.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Test

class InboxFolderTest {
    private val folders = emptyList<InboxFolder>()
        .withNew("Work", setOf(1))
        .withNew("Family", emptySet())
        .withNew("Banks", emptySet())

    private fun List<InboxFolder>.names() = map { it.name }

    @Test
    fun `folders take conversations in and out`() {
        assertEquals("کار", emptyList<InboxFolder>().withNew(" کار ", emptySet()).single().name)
        assertEquals(setOf(1L, 2L), folders.toggled(1, setOf(1, 2)).first().threads)
        assertEquals(emptySet<Long>(), folders.toggled(1, setOf(1)).first().threads)
        assertEquals("شرکت", folders.renamed(1, "شرکت").first().name)
    }

    @Test
    fun `a dragged folder keeps its place, and stops at either end`() {
        assertEquals(listOf("Family", "Work", "Banks"), folders.moved(1, 1).names())
        assertEquals(listOf("Banks", "Work", "Family"), folders.moved(3, -5).names())
        assertEquals(folders, folders.moved(3, 1))
        assertEquals(folders, folders.moved(99, 1))
    }

    @Test
    fun `a saved order keeps a folder it does not know at the end`() {
        assertEquals(listOf("Banks", "Work", "Family"), folders.inOrder(listOf(3, 1)).names())
        assertEquals(setOf(1L), folders.inOrder(listOf(3, 2, 1)).last().threads)
    }
}
