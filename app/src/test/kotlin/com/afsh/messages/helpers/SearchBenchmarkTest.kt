package com.afsh.messages.helpers

import com.afsh.messages.search.SearchCorpus
import com.afsh.messages.search.SearchTopic
import com.afsh.messages.search.Surface
import com.afsh.messages.search.TextCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs every [SearchCorpus] case through the code each search page uses and prints right and wrong answers per
 * topic. A miss and a false match both fail it. The same corpus runs against real Room in `SearchBenchmarkChecks`.
 */
class SearchBenchmarkTest {
    private val subject = SearchSubject()

    private class Score(var hit: Int = 0, var missed: Int = 0, var falseMatch: Int = 0, var rejected: Int = 0) {
        val failures = ArrayList<String>()
        fun add(expected: Boolean, actual: Boolean, describe: () -> String) {
            when {
                expected && actual -> hit++
                expected -> missed++
                actual -> falseMatch++
                else -> rejected++
            }
            if (expected != actual && failures.size < SHOWN_FAILURES) failures += describe()
        }
    }

    @Test
    fun `the corpus is large and has both kinds of answer for every topic`() {
        val cases = SearchCorpus.textCases
        assertTrue("only ${cases.size} text cases", cases.size > 7_000)
        assertTrue(cases.count { !it.found } > cases.size / 5)
        val tested = cases.map { it.topic }.toSet() + SearchCorpus.numberCases.map { it.topic }
        assertEquals(SearchTopic.entries.toSet(), tested)
    }

    @Test
    fun `every page finds the text it should and nothing else`() {
        val scores = Surface.entries.flatMap { surface ->
            SearchCorpus.textCases.groupBy { it.topic }.map { (topic, cases) ->
                val score = Score()
                cases.forEach { case ->
                    val found = subject.finds(surface, case.stored, case.query)
                    score.add(case.found, found) { "$surface ${case.show()}" }
                }
                "$surface $topic #${topic.issue}" to score
            }
        }
        report("TEXT", scores)
    }

    @Test
    fun `numbers are found however they are written`() {
        val scores = listOf(Surface.CHAT_NAME, Surface.NEW_MESSAGE).flatMap { surface ->
            SearchCorpus.numberCases.groupBy { it.topic }.map { (topic, cases) ->
                val score = Score()
                cases.forEach { case ->
                    val found = subject.findsPerson(surface, case.name, case.number, case.query)
                    score.add(case.found, found) { "$surface $case" }
                }
                "$surface $topic #${topic.issue}" to score
            }
        }
        report("NUMBERS", scores)
    }

    @Test
    fun `a found text is highlighted where it matches`() {
        val scores = SearchCorpus.textCases.groupBy { it.topic }.map { (topic, cases) ->
            val score = Score()
            cases.forEach { case ->
                val ranges = subject.highlights(case.stored, case.query)
                val marked = if (case.highlight == null) {
                    ranges.isNotEmpty()
                } else {
                    val start = case.stored.indexOf(case.highlight)
                    start until start + case.highlight.length in ranges
                }
                score.add(case.found, marked) { "${case.show()} -> $ranges" }
            }
            "$topic #10" to score
        }
        report("HIGHLIGHT", scores)
    }

    @Test
    fun `a whole mailbox is searched, old messages too`() {
        val mailbox = SearchCorpus.mailbox(MAILBOX_SIZE)
        val scores = mailbox.cases.map { case ->
            val score = Score()
            val found = subject.search(mailbox, case.query, case.threadId)
            case.expected.forEach { key -> score.add(true, key in found) { "missed $key" } }
            found.filter { it !in case.expected }.forEach { key -> score.add(false, true) { "wrong $key" } }
            if (case.expected.toSet() == found.toSet()) {
                score.add(true, found == case.expected) { "order: $found, not ${case.expected}" }
            }
            "${case.about} #${case.issue}" to score
        }
        report("MAILBOX", scores)
    }

    private fun report(title: String, scores: List<Pair<String, Score>>) {
        println("== $title ==")
        println("%-48s %7s %7s %7s %7s".format("", "found", "MISSED", "WRONG", "none"))
        scores.forEach { (name, score) ->
            println("%-48s %7d %7d %7d %7d".format(name, score.hit, score.missed, score.falseMatch, score.rejected))
        }
        val failures = scores.flatMap { it.second.failures }
        val wrong = scores.sumOf { it.second.missed + it.second.falseMatch }
        assertTrue("$wrong wrong answers, such as:\n${failures.joinToString("\n")}", wrong == 0)
    }

    private fun TextCase.show() =
        "$topic ${stored.visible()} <- ${query.visible()} should ${if (found) "match" else "not match"}"

    private fun String.visible() = '"' + replace("\u200c", "<zwnj>").replace("\n", "\\n") + '"'

    private companion object {
        const val SHOWN_FAILURES = 4
        const val MAILBOX_SIZE = 20_000
    }
}
