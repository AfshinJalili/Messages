package com.afsh.messages.ui.search

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** The last row while more messages match. It composes only once it scrolls into view, and then asks for them. */
internal fun LazyListScope.loadMoreAtEnd(state: SearchUiState, onMore: () -> Unit) {
    if (!state.canLoadMore) return
    item(key = "more") {
        // Once per list length: a search that failed and added nothing must not run in a loop.
        var askedAt by remember { mutableIntStateOf(-1) }
        LaunchedEffect(state.matches.size, state.loading) {
            if (!state.loading && askedAt != state.matches.size) {
                askedAt = state.matches.size
                onMore()
            }
        }
        LinearProgressIndicator(Modifier.widthIn(max = SearchContentWidth).fillMaxWidth())
    }
}
