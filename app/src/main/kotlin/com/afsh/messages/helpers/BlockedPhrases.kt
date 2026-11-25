package com.afsh.messages.helpers

/**
 * How a blocked phrase matches a message body. One home for the rule: the receivers ask
 * [containsBlockedPhrase], and the Spam "why" highlighting asks [blockedPhraseMatches].
 */

/** True when any of [phrases] occurs in [body]. */
fun containsBlockedPhrase(phrases: Collection<String>, body: String): Boolean =
    phrases.any { phrase -> phrase.isNotEmpty() && body.contains(phrase, ignoreCase = true) }

/** Where each blocked phrase occurs in [body], for highlighting why a phrase rule matched. */
fun blockedPhraseMatches(phrases: Collection<String>, body: String): List<IntRange> = phrases.filter { it.isNotEmpty() }.flatMap { phrase ->
    generateSequence(body.indexOf(phrase, ignoreCase = true).takeIf { it >= 0 }) { from ->
        body.indexOf(phrase, from + phrase.length, ignoreCase = true).takeIf { it >= 0 }
    }.map { it until it + phrase.length }.toList()
}
