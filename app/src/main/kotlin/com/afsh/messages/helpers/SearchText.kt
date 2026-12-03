package com.afsh.messages.helpers

/**
 * Single owner of search normalization and matching across the app (see `AGENTS.md`).
 * Normalizes Arabic/Persian `ي`/`ی` and `ك`/`ک` and folds case while preserving the original text.
 */
fun normalizeSearchText(text: CharSequence): String = buildString(text.length) {
    for (i in text.indices) {
        append(
            when (val c = text[i]) {
                '\u064A' -> '\u06CC'
                '\u0643' -> '\u06A9'
                else -> c.lowercaseChar()
            },
        )
    }
}

/** True when [text] contains [query] under [normalizeSearchText]. Blank queries never match. */
fun CharSequence.containsSearchQuery(query: String): Boolean {
    val needle = normalizeSearchText(query.trim())
    if (needle.isEmpty() || length < needle.length) return false
    return normalizeSearchText(this).contains(needle)
}

/** Non-overlapping match ranges for [query] in [text] under [normalizeSearchText]. */
fun findSearchRanges(text: CharSequence, query: String): List<IntRange> {
    val needle = normalizeSearchText(query.trim())
    if (needle.isEmpty() || text.length < needle.length) return emptyList()
    val haystack = normalizeSearchText(text)
    val ranges = ArrayList<IntRange>()
    var from = 0
    while (from <= haystack.length - needle.length) {
        val hit = haystack.indexOf(needle, startIndex = from)
        if (hit < 0) break
        ranges += hit until (hit + needle.length)
        from = hit + needle.length
    }
    return ranges
}
