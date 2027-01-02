package com.afsh.messages.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.afsh.messages.R
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult

/** [matches] in the order they come: the people and the messages, each under a heading. */
internal fun LazyListScope.searchResults(
    state: SearchUiState,
    matches: List<SearchMatch>,
    unfolded: Set<Long>,
    onUnfold: (threadId: Long) -> Unit,
    onOpen: (SearchResult) -> Unit,
    onMore: () -> Unit,
) {
    matches.groupBy { it.person }.forEach { (people, results) ->
        item(key = "heading:$people") {
            SearchHeading(stringResource(if (people) R.string.search_people else R.string.messages))
        }
        val rows = if (people || state.entry) results.map { SearchRow(it) } else foldMessages(results, unfolded)
        items(rows, key = { it.match.key }) { row ->
            Column(Modifier.widthIn(max = SearchContentWidth).fillMaxWidth()) {
                SearchResultRow(row.match.result, state.query, onOpen)
                if (row.hidden > 0) {
                    TextButton(onClick = { onUnfold(row.match.result.threadId) }) {
                        Text(pluralStringResource(R.plurals.search_more_in_conversation, row.hidden, row.hidden))
                    }
                }
            }
        }
        // Here and not at the end of the list: people may come after the messages, and are all shown already.
        if (!people) loadMoreAtEnd(state, rows.size, onMore)
    }
}

@Composable
internal fun searchCountHeading(state: SearchUiState, matches: List<SearchMatch>): String {
    val onlyContacts = state.filter == SearchFilter.PEOPLE ||
        (matches.isNotEmpty() && matches.all { it.person && it.result.contactNumber != null })
    return if (onlyContacts) {
        pluralStringResource(R.plurals.people_count, matches.size, matches.size)
    } else {
        stringResource(state.countLabel, matches.size, conversationCount(matches))
    }
}
