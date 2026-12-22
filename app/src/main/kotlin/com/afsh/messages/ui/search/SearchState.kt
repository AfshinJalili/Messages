package com.afsh.messages.ui.search

import androidx.annotation.StringRes
import com.afsh.messages.R
import com.afsh.messages.helpers.ImportProgress
import com.afsh.messages.helpers.findSearchRanges
import com.afsh.messages.models.SearchMatch

const val SEARCH_DEBOUNCE_MS = 200L
const val SEARCH_TRANSITION_MS = 250

/** Messages shown at first, and added each time the end of the list is reached. */
const val SEARCH_PAGE = 100

/** Contacts without a conversation shown among all results, so messages stay in reach; People shows every one. */
private const val CONTACTS_AMONG_ALL = 5

enum class SearchFilter(@StringRes val label: Int) {
    ALL(R.string.inbox_all),
    MESSAGES(R.string.messages),
    PEOPLE(R.string.search_people),
    MEDIA(R.string.search_media),
}

data class SearchUiState(
    val open: Boolean = false,
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val matches: List<SearchMatch> = emptyList(),
    val recent: List<String> = emptyList(),
    /** How often each conversation was opened from [query] before it was typed. Opening one now moves nothing. */
    val opened: Map<Long, Int> = emptyMap(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val importProgress: ImportProgress? = null,
    /** How many messages were asked for, and whether [more] match. */
    val limit: Int = SEARCH_PAGE,
    val more: Boolean = false,
    /** [matches] were looked up for the Media filter alone, so other filters need a new search. */
    val mediaOnly: Boolean = false,
) {
    val entry get() = query.isBlank()
    val showingHistory get() = entry && filter == SearchFilter.ALL
    val visibleMatches: List<SearchMatch> get() {
        if (filter == SearchFilter.ALL) {
            var contacts = 0
            return matches.filter { it.result.contactNumber == null || contacts++ < CONTACTS_AMONG_ALL }
        }
        return matches.filter {
            when (filter) {
                SearchFilter.ALL -> true
                SearchFilter.MESSAGES -> !it.person
                SearchFilter.PEOPLE -> it.person
                SearchFilter.MEDIA -> if (entry) it.photo else it.media
            }
        }
    }

    /** More of what [filter] shows can be loaded. People are never cut short. */
    val canLoadMore get() = more && filter != SearchFilter.PEOPLE

    @get:StringRes
    val countLabel get() = if (canLoadMore) R.string.search_result_count_more else R.string.search_result_count

    /** Another filter takes a new search: these results are cut short, still on their way, or for Media alone. */
    val filterNeedsSearch get() = entry || more || loading || mediaOnly
}

/** A result on the screen, and how many more of its conversation's are [hidden] behind it. */
data class SearchRow(val match: SearchMatch, val hidden: Int = 0)

/** The first message of each conversation, so that none fills the page, and every message of an [unfolded] one. */
fun foldMessages(messages: List<SearchMatch>, unfolded: Set<Long>): List<SearchRow> =
    messages.groupBy { it.result.threadId }.flatMap { (threadId, matches) ->
        if (threadId in unfolded) {
            matches.map { SearchRow(it) }
        } else {
            listOf(SearchRow(matches.first(), hidden = matches.size - 1))
        }
    }

/** How many conversations [matches] are in. A contact without one counts for none. */
fun conversationCount(matches: List<SearchMatch>): Int =
    matches.filter { it.result.contactNumber == null }.distinctBy { it.result.threadId }.size

/** Keep enough context before the first match to make a long message recognisable. */
fun searchExcerpt(text: String, query: String): String {
    val match = findSearchRanges(text, query).firstOrNull()?.first ?: 0
    val start = (match - EXCERPT_CONTEXT_CHARS).coerceAtLeast(0)
    return if (start == 0) text else "…${text.substring(start)}"
}

private const val EXCERPT_CONTEXT_CHARS = 40
