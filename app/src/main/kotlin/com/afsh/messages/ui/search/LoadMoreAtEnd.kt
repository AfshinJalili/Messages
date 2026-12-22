package com.afsh.messages.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.afsh.messages.R

/**
 * The row after the messages while more of them match. It composes only once it scrolls into view, and then asks for
 * them. When they all went behind a conversation already among the [rows], it asks no further by itself: the end of
 * the list would stay in view until the whole mailbox was read.
 */
internal fun LazyListScope.loadMoreAtEnd(state: SearchUiState, rows: Int, onMore: () -> Unit) {
    if (!state.canLoadMore) return
    item(key = "more") {
        // Once per list length: a search that failed or added nothing to see must not run in a loop.
        var askedAt by remember { mutableIntStateOf(-1) }
        LaunchedEffect(rows, state.loading) {
            if (!state.loading && askedAt != rows) {
                askedAt = rows
                onMore()
            }
        }
        Column(Modifier.widthIn(max = SearchContentWidth).fillMaxWidth()) {
            if (state.loading || askedAt != rows) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                TextButton(onClick = onMore) { Text(stringResource(R.string.search_older)) }
            }
        }
    }
}
