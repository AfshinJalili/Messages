package com.afsh.messages.ui.newmessage

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactSectionsTest {
    private fun person(name: String) = Person(name, photoUri = "", phones = listOf(PhoneChoice("0912", "")))

    @Test
    fun `contacts fall under the first letter of their name, in arrival order`() {
        val sections = contactSections(listOf(person("Ali"), person("amir"), person("Bita"), person("Sara Rahimi")))
        assertEquals(listOf("A", "B", "S"), sections.map { it.letter })
        assertEquals(listOf("Ali", "amir"), sections.first().people.map { it.name })
    }

    @Test
    fun `Persian names get their own letter`() {
        val sections = contactSections(listOf(person("مینا"), person("محمد"), person("سارا")))
        assertEquals(listOf("م", "س"), sections.map { it.letter })
        assertEquals(2, sections.first().people.size)
    }

    @Test
    fun `names that start with no letter share one heading`() {
        val sections = contactSections(listOf(person("+98 912 555 0100"), person("  "), person("7-Eleven")))
        assertEquals(listOf("#"), sections.map { it.letter })
        assertEquals(3, sections.single().people.size)
    }

    @Test
    fun `leading spaces do not hide the letter`() {
        assertEquals(listOf("N"), contactSections(listOf(person("  Nima"))).map { it.letter })
    }
}
