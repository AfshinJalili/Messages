package com.afsh.messages.helpers

import com.afsh.messages.models.SearchMatch
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow

/** How close a conversation is to the user. */
data class SearchTie(
    /** Someone in the contacts or a group, not a business, a service or an unknown number. */
    val personal: Boolean = false,
    val pinned: Boolean = false,
    /** The user's own messages among the cached ones. The strongest sign: nobody answers an advert. */
    val sent: Int = 0,
    /** How often this conversation was opened from the same query before. */
    val opened: Int = 0,
)

/** A search result with its place in the order. [strength], 0 to 1, is how well its text answers the query. */
data class RankedMatch(val match: SearchMatch, val strength: Double, val score: Double)

/**
 * How well [name] answers [query]. Its first word counts most: "Dad" stands for "Dad (mobile)" before "Mum and Dad",
 * and for either before "Dadford". Emoji and signs before the first letter do not count as a word.
 */
fun nameStrength(query: SearchQuery, name: String): Double = query.ranges(name).maxOfOrNull { range ->
    val leads = (0 until range.first).none { name[it].isLetterOrDigit() }
    val startsWord = leads || !name.isInWord(range.first - 1)
    val endsWord = !name.isInWord(range.last + 1)
    when {
        leads && (range.last + 1 until name.length).none { name[it].isLetterOrDigit() } -> 1.0
        leads && endsWord -> NAME_FIRST_WORD
        leads -> NAME_START
        startsWord && endsWord -> NAME_LATER_WORD
        startsWord -> NAME_LATER_WORD_START
        else -> NAME_INSIDE_WORD
    }
} ?: 0.0

/** How well a message's [text] answers [query]. Where in the text it is says nothing; whether it is a word does. */
fun textStrength(query: SearchQuery, text: String): Double = query.ranges(text).maxOfOrNull { range ->
    val startsWord = !text.isInWord(range.first - 1)
    when {
        startsWord && !text.isInWord(range.last + 1) -> 1.0
        startsWord -> TEXT_WORD_START
        else -> TEXT_INSIDE_WORD
    }
} ?: 0.0

/**
 * Where a result stands among the others. How well it answers the query weighs most, then how close its conversation
 * is, and only then how recent it is: by recency alone, today's advert from "Ali Baba" came above "Baba". Null
 * [ageMillis] is someone with no messages yet.
 */
fun searchScore(strength: Double, tie: SearchTie, ageMillis: Long?): Double {
    val exchange = min(1.0, ln(1.0 + tie.sent) / ln(1.0 + SENT_ENOUGH))
    val closeness = (if (tie.personal) CLOSE_PERSONAL else 0.0) +
        (if (tie.pinned) CLOSE_PINNED else 0.0) +
        CLOSE_SENT * exchange
    val recency = if (ageMillis == null) 0.0 else 2.0.pow(-ageMillis.coerceAtLeast(0) / RECENCY_HALF_LIFE_MILLIS)
    return STRENGTH_WEIGHT * strength +
        CLOSENESS_WEIGHT * min(1.0, closeness) +
        RECENCY_WEIGHT * recency +
        OPENED_WEIGHT * min(1.0, tie.opened / OPENED_ENOUGH)
}

/** [score] of a message with a one-time code: what the search is for while the code works, and clutter after that. */
fun oneTimeCodeScore(score: Double, ageMillis: Long): Double =
    if (ageMillis < CODE_LIFE_MILLIS) score + LIVE_CODE_BONUS else score * EXPIRED_CODE_SHARE

/**
 * The order results are shown in. People come first when the query starts a word of someone's name, or nothing else
 * answers it better; otherwise messages do. A conversation's messages stay together, best first.
 *
 * [messages] come newest first and may be cut short, and scrolling adds [pageSize] more at a time. Each page is
 * ranked by itself, so what is already on screen keeps its place when the next one arrives.
 */
fun orderSearchResults(people: List<RankedMatch>, messages: List<RankedMatch>, pageSize: Int): List<SearchMatch> {
    val conversations = LinkedHashMap<Long, List<RankedMatch>>()
    messages.chunked(pageSize).forEach { page ->
        page.sortedByDescending { it.score }.groupBy { it.match.result.threadId }.forEach { (threadId, hits) ->
            conversations[threadId] = conversations[threadId].orEmpty() + hits
        }
    }
    val rankedPeople = people.sortedByDescending { it.score }
    val rankedMessages = conversations.values.flatten()

    val bestMessage = rankedMessages.firstOrNull()?.score ?: 0.0
    val peopleLead = people.any { it.strength >= NAME_LATER_WORD_START } ||
        (rankedPeople.firstOrNull()?.score ?: 0.0) >= bestMessage
    val ranked = if (peopleLead) rankedPeople + rankedMessages else rankedMessages + rankedPeople
    return ranked.map { it.match }
}

/** Whether the character at [index] is part of a word. An accent belongs to its letter; outside the text is not. */
private fun String.isInWord(index: Int) =
    getOrNull(index)?.let { it.isLetterOrDigit() || it.category == CharCategory.NON_SPACING_MARK } == true

/** A number answers the query as well as a word inside a name does: it finds someone, but names nobody. */
const val NUMBER_STRENGTH = 0.5

private const val NAME_FIRST_WORD = 0.9
private const val NAME_START = 0.8
private const val NAME_LATER_WORD = 0.6
private const val NAME_LATER_WORD_START = 0.45
private const val NAME_INSIDE_WORD = 0.2
private const val TEXT_WORD_START = 0.8
private const val TEXT_INSIDE_WORD = 0.3

private const val STRENGTH_WEIGHT = 45
private const val CLOSENESS_WEIGHT = 40
private const val RECENCY_WEIGHT = 15

/** Three openings can lift a stranger over a friend whose name answers no better; one wrong tap cannot. */
private const val OPENED_WEIGHT = 30
private const val OPENED_ENOUGH = 3.0

private const val CLOSE_PERSONAL = 0.15
private const val CLOSE_PINNED = 0.5
private const val CLOSE_SENT = 0.7

/** Of the newest [MESSAGES_LIMIT] messages the cache holds, this many of the user's own make a real exchange. */
private const val SENT_ENOUGH = 20.0

private const val RECENCY_HALF_LIFE_MILLIS = 30.0 * 24 * 60 * 60 * 1000

private const val CODE_LIFE_MILLIS = 10 * 60 * 1000L
private const val LIVE_CODE_BONUS = 40
private const val EXPIRED_CODE_SHARE = 0.35
