@file:Suppress("MatchingDeclarationName") // The owner of every search text rule, not only of SearchQuery.

package com.afsh.messages.helpers

import com.afsh.commons.extensions.canonicalNumber
import com.afsh.commons.extensions.nationalDigits
import java.text.Normalizer

/**
 * Single owner of search normalization and matching across the app (see `CODING_STANDARDS.md`). Every search field
 * asks a [SearchQuery], so a text found on one page is found, and highlighted, on all of them.
 *
 * Two texts are the same to search when they differ only in:
 * - case, in any script, and accents or Arabic vowel marks;
 * - Arabic or Persian letters for one sound (`ي`/`ی`, `ك`/`ک`, `أ`/`ا`, `ة`/`ه`), and digits (`۱`/`١`/`1`);
 * - tatweel and invisible characters such as direction marks;
 * - the length of a run of white space, or a ZWNJ against a space or nothing.
 *
 * The spam filter folds text its own way (`foldSpamText`): its model and patterns are tuned on that folding, so a
 * change here must not reach it.
 */
class SearchQuery(raw: String) {
    private val needle = foldNeedle(raw)
    private val number = raw.trim().canonicalNumber()

    /** The query as it is compared, so two spellings of one query have one key to remember it by. */
    val key: String get() = needle.replace(ZWNJ, ' ')

    /** Nothing to look for. A blank query matches nothing. */
    val isBlank get() = needle.isEmpty()

    /** Whether [text] contains the query. */
    fun matches(text: CharSequence): Boolean {
        if (isBlank) return false
        for (start in text.indices) if (matchEnd(text, start) > start) return true
        return false
    }

    /** Where the query occurs in [text], in order and without overlaps. The ranges index [text] as it is. */
    fun ranges(text: CharSequence): List<IntRange> {
        if (isBlank) return emptyList()
        val ranges = ArrayList<IntRange>()
        var start = 0
        while (start < text.length) {
            val end = matchEnd(text, start)
            if (end > start) {
                ranges += start until end
                start = end
            } else {
                start++
            }
        }
        return ranges
    }

    /**
     * Whether the query is a phone number, whole or in part, that [address] has. A number with a country code and
     * the same one dialled at home are one number: `0912…` finds `+98912…`, and the other way round. A query with
     * any letter is a name, so its digits are not looked for in numbers.
     */
    fun matchesNumber(address: String): Boolean {
        val typed = number ?: return false
        val stored = address.canonicalNumber() ?: return false
        return when {
            typed.startsWith('+') && stored.startsWith('+') -> stored.startsWith(typed)
            typed.startsWith('+') -> stored.length >= MIN_NATIONAL_LENGTH &&
                typed.nationalDigits().let { it.isNotEmpty() && stored.removePrefix("0").startsWith(it) }
            stored.contains(typed) -> true
            else -> stored.startsWith('+') && typed.startsWith('0') && typed.length > 1 &&
                stored.nationalDigits().startsWith(typed.drop(1))
        }
    }

    /** The end of the match that starts at [start], or -1. A match starts on a character that counts. */
    @Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements") // One scan step per kind of character.
    private fun matchEnd(text: CharSequence, start: Int): Int {
        if (foldSearchChar(text[start]) != needle[0]) return -1
        var i = start
        var n = 0
        while (n < needle.length) {
            if (i == text.length) return -1
            val c = foldSearchChar(text[i])
            when {
                c == DROPPED -> i++
                c.isGap() -> {
                    val end = gapEnd(text, i)
                    if (needle[n].isGap()) n++ else if (hasSpace(text, i, end)) return -1
                    i = end
                }
                c == needle[n] -> {
                    i++
                    n++
                }
                // The query's joiner over text written as one word.
                needle[n] == ZWNJ -> n++
                else -> return -1
            }
        }
        // A mark belongs to the letter before it, so a highlight does not split the two.
        while (i < text.length && foldSearchChar(text[i]) == DROPPED) i++
        return i
    }

    /** The end of the run of spaces, joiners and dropped characters at [start]. */
    private fun gapEnd(text: CharSequence, start: Int): Int {
        var end = start
        while (end < text.length && foldSearchChar(text[end]).let { it.isGap() || it == DROPPED }) end++
        return end
    }

    private fun hasSpace(text: CharSequence, start: Int, end: Int) =
        (start until end).any { foldSearchChar(text[it]) == ' ' }

    private companion object {
        /** Shorter stored numbers are short codes, which have no national form. */
        const val MIN_NATIONAL_LENGTH = 7

        /** [raw] folded and trimmed, each gap as one space, or as one [ZWNJ] when it has no space. */
        fun foldNeedle(raw: String): String {
            val needle = StringBuilder(raw.length)
            for (c in raw) {
                val folded = foldSearchChar(c)
                val gapBefore = needle.isEmpty() || needle.last().isGap()
                when {
                    folded == DROPPED -> Unit
                    !folded.isGap() || !gapBefore -> needle.append(folded)
                    folded == ' ' && needle.isNotEmpty() -> needle.setCharAt(needle.length - 1, ' ')
                }
            }
            return needle.trim { it.isGap() }.toString()
        }
    }
}

/** True when this text contains [query] as [SearchQuery] sees it. Blank queries never match. */
fun CharSequence.containsSearchQuery(query: String): Boolean = SearchQuery(query).matches(this)

/** Non-overlapping match ranges for [query] in [text], as [SearchQuery] sees it. */
fun findSearchRanges(text: CharSequence, query: String): List<IntRange> = SearchQuery(query).ranges(text)

private const val ZWNJ = '\u200c'

/** Whether this folded character stands between words. */
private fun Char.isGap() = this == ' ' || this == ZWNJ

/** Stands for a character that search skips. */
private const val DROPPED = '\uFFFF'

private const val ASCII_END = 0x80
private val asciiFolds = CharArray(ASCII_END) { computeFold(it.toChar()) }

/** Folds seen so far, by character; 0 is "not yet". A race only computes the same value twice. */
private val folds = CharArray(Char.MAX_VALUE.code + 1)

private fun foldSearchChar(c: Char): Char {
    if (c.code < ASCII_END) return asciiFolds[c.code]
    val known = folds[c.code]
    if (known.code != 0) return known
    return computeFold(c).also { folds[c.code] = it }
}

/** [c] as search compares it, one character for one, so ranges keep indexing the original text. */
private fun computeFold(c: Char): Char = when {
    c == ZWNJ -> ZWNJ
    c.isWhitespace() -> ' '
    c.isIgnoredBySearch() -> DROPPED
    c.isSurrogate() -> c
    c.isDigit() -> '0' + Character.digit(c, DECIMAL)
    else -> foldLetter(baseCharacter(c))
}

/** [c] without its accents; itself when it stands for several characters. */
private fun baseCharacter(c: Char): Char =
    Normalizer.normalize(c.toString(), Normalizer.Form.NFKD)
        .filterNot { it.isIgnoredBySearch() }
        .singleOrNull()
        ?.takeUnless { it.isWhitespace() }
        ?: c

private fun foldLetter(c: Char): Char = when (c) {
    '\u0649' -> '\u06CC' // Alef Maqsura → Persian Yeh
    '\u064A' -> '\u06CC' // Arabic Yeh → Persian Yeh
    '\u0643' -> '\u06A9' // Arabic Kaf → Persian Kaf
    '\u0671' -> '\u0627' // Alef Wasla → Alef
    '\u0629', '\u06D5', '\u06C1', '\u06BE' -> '\u0647' // Teh Marbuta and the other Hehs → Heh
    // Through upper case first, so letters with two lower-case forms (σ and ς, i and ı) meet.
    else -> c.uppercaseChar().lowercaseChar()
}

/**
 * This text as rules read it: Persian letters whichever keyboard wrote them (`خريد` is `خرید`), 0-9 digits, and no
 * tatweel, vowel or direction marks. Lines stay.
 */
internal fun String.foldForRules(): String = buildString(length) {
    for (c in this@foldForRules) {
        when {
            c.isIgnoredBySearch() -> Unit
            c.isDigit() -> append('0' + Character.digit(c, DECIMAL))
            else -> append(foldLetter(c))
        }
    }
}

/** Accents, Arabic vowel marks, emoji variation selectors, tatweel and invisible formatting. */
private fun Char.isIgnoredBySearch() = when (this) {
    in '\u0300'..'\u036F', in '\u0610'..'\u061A', in '\u064B'..'\u065F', '\u0670' -> true
    in '\uFE00'..'\uFE0F', '\u0640' -> true
    in '\u06D6'..'\u06ED' -> category == CharCategory.NON_SPACING_MARK
    else -> category == CharCategory.FORMAT && this != ZWNJ
}

private const val DECIMAL = 10

/** Persian and Arabic digits as 0-9; the rest stays, at the same place. */
internal fun String.latinDigits(): String = buildString(length) {
    for (c in this@latinDigits) append(if (c.isDigit()) '0' + Character.digit(c, DECIMAL) else c)
}
