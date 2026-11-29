package com.afsh.messages.helpers

/**
 * How a blocked phrase matches a message body. One home for the rule: the receivers ask
 * [containsBlockedPhrase], and the Spam "why" highlighting asks [blockedPhraseMatches].
 *
 * A phrase is its words in order. Between two words the body may have any run of spaces,
 * hyphens, underscores or joiners (ZWNJ, ZWJ), or nothing at all, so "Black Friday" also catches
 * "BlackFriday", "black-friday" and "بلک‌فرایدی" for "بلک فرایدی". Inside a word nothing is
 * loosened: a one-word phrase matches as plain text, as it always has. Case is ignored, and both
 * sides go through [foldSpamText] (Arabic Yeh/Kaf, Persian digits, diacritics, tatweel, bidi
 * marks), so ranges still index the original body.
 */

/** What may sit between two words of a phrase, in the phrase or in the body. */
private const val WORD_GAP = "[\\s_\\-\\u200c\\u200d]"
private val PHRASE_WORDS = Regex("$WORD_GAP+")

/** Null for a phrase with no words, which never matches. */
private fun phraseRegex(phrase: String): Regex? {
    val words = foldSpamText(phrase).folded.split(PHRASE_WORDS).filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    return Regex(words.joinToString("$WORD_GAP*") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
}

/** True when any of [phrases] occurs in [body]. */
fun containsBlockedPhrase(phrases: Collection<String>, body: String): Boolean {
    val text = foldSpamText(body)
    return phrases.any { phrase -> phraseRegex(phrase)?.containsMatchIn(text.folded) == true }
}

/** Where each blocked phrase occurs in [body], for highlighting why a phrase rule matched. */
fun blockedPhraseMatches(phrases: Collection<String>, body: String): List<IntRange> {
    val text = foldSpamText(body)
    return phrases.flatMap { phrase ->
        phraseRegex(phrase)?.findAll(text.folded)?.filter { !it.range.isEmpty() }?.map { text.originalRange(it.range) }?.toList().orEmpty()
    }
}
