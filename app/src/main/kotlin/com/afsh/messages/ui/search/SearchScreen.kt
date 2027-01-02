package com.afsh.messages.ui.search

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshIllustration
import com.afsh.messages.ui.components.EmptyState
import com.afsh.messages.ui.components.fadingScrollEdges
import com.afsh.messages.ui.Afsh
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.helpers.findSearchRanges
import com.afsh.messages.models.SearchResult
import com.afsh.messages.ui.components.ContentDirection
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.ImportNotice
import com.afsh.messages.ui.components.NumberBadge
import com.afsh.messages.ui.components.SearchField
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.withLabelDirection

private val ControlHeight = 56.dp
private val TouchTarget = 48.dp
internal val SearchContentWidth = 640.dp
private const val EXCERPT_LINES = 3

@Composable
fun SearchInput(
    query: String,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    SearchField(
        query = query,
        onQuery = onQuery,
        hint = stringResource(R.string.search_query_hint),
        modifier = modifier.fillMaxWidth().focusRequester(focus),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        leadingIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    AfshIcon.ArrowBack.painter(),
                    stringResource(R.string.search_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
        onClear = {
            onQuery("")
            focus.requestFocus()
            keyboard?.show()
        },
    )
}

@Composable
fun SearchContent(
    state: SearchUiState,
    onQuery: (String) -> Unit,
    onFilter: (SearchFilter) -> Unit,
    onOpen: (SearchResult) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onMore: () -> Unit = {},
    onRemoveRecent: (String) -> Unit = {},
) {
    val matches = remember(state.matches, state.filter, state.entry) { state.visibleMatches }
    val listState = rememberLazyListState()
    var unfolded by remember(state.query, state.filter) { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(state.query, state.filter) { listState.scrollToItem(0) }
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(Afsh.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "filters") { SearchFilters(state, onFilter) }
        state.importProgress?.let { progress ->
            item(key = "import") { ImportNotice(progress, Modifier.widthIn(max = SearchContentWidth).fillMaxWidth()) }
        }
        when {
            state.showingHistory -> {
                item(key = "recent-heading") { SearchHeading(stringResource(R.string.recent_searches)) }
                items(state.recent, key = { "recent:$it" }) { query ->
                    RecentSearchRow(query, onQuery, onRemoveRecent)
                }
                item(key = "help") {
                    Text(
                        stringResource(R.string.search_help),
                        modifier = Modifier.widthIn(max = SearchContentWidth).fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.loading && matches.isEmpty() -> item(key = "loading") {
                LinearProgressIndicator(Modifier.widthIn(max = SearchContentWidth).fillMaxWidth())
            }
            state.failed && matches.isEmpty() -> item(key = "error") { SearchError(onRetry) }
            matches.isEmpty() -> item(key = "empty") { SearchEmpty(state.query) }
            else -> {
                if (state.loading) {
                    item(key = "refresh") {
                        LinearProgressIndicator(Modifier.widthIn(max = SearchContentWidth).fillMaxWidth())
                    }
                }
                if (state.failed) {
                    item(key = "refresh-error") { SearchError(onRetry) }
                }
                item(key = "count") {
                    SearchHeading(searchCountHeading(state, matches))
                }
                searchResults(state, matches, unfolded, { unfolded = unfolded + it }, onOpen, onMore)
            }
        }
    }
}

@Composable
private fun SearchFilters(state: SearchUiState, onFilter: (SearchFilter) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val filters = if (state.entry) {
        listOf(SearchFilter.ALL, SearchFilter.PEOPLE, SearchFilter.MEDIA)
    } else {
        SearchFilter.entries
    }
    val scroll = rememberScrollState()
    Row(
        Modifier.widthIn(max = SearchContentWidth).fillMaxWidth()
            .fadingScrollEdges(scroll).horizontalScroll(scroll).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
    ) {
        filters.forEach { filter ->
            val active = filter == state.filter
            val label = when {
                state.entry && filter == SearchFilter.ALL -> R.string.search_recent
                state.entry && filter == SearchFilter.MEDIA -> R.string.search_photos
                else -> filter.label
            }
            Box(
                Modifier
                    .heightIn(min = TouchTarget)
                    .clip(CircleShape)
                    .background(if (active) Afsh.colors.selected.container else colors.surfaceContainer)
                    .selectable(selected = active, role = Role.Tab, onClick = { onFilter(filter) })
                    .padding(horizontal = Afsh.spacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) Afsh.colors.selected.content else colors.primary,
                )
            }
        }
    }
}

@Composable
internal fun SearchHeading(text: String) {
    Text(
        text.uppercase(),
        Modifier.widthIn(max = SearchContentWidth).fillMaxWidth().semantics { heading() },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SearchEmpty(query: String) {
    val title = if (query.isBlank()) {
        stringResource(R.string.search_nothing_yet)
    } else {
        stringResource(R.string.search_nothing_for, isolate(query))
    }
    EmptyState(
        title = title,
        text = stringResource(R.string.search_empty_hint),
        illustration = AfshIllustration.EmptySearch,
        modifier = Modifier.widthIn(max = SearchContentWidth).fillMaxWidth(),
    )
}

@Composable
internal fun SearchResultRow(result: SearchResult, query: String, onOpen: (SearchResult) -> Unit) {
    Column(
        Modifier.widthIn(max = SearchContentWidth).fillMaxWidth()
            .clickable { onOpen(result) }
            .padding(vertical = Afsh.spacing.md, horizontal = Afsh.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HighlightedText(result.title, query, Modifier.weight(1f, fill = false), title = true)
                result.numberLabel?.let { NumberBadge(it) }
            }
            Text(
                result.date,
                style = MaterialTheme.typography.bodySmall.withLabelDirection(result.date, LocalLayoutDirection.current),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val excerpt = remember(result.snippet, query) { searchExcerpt(result.snippet, query) }
        HighlightedText(excerpt, query, Modifier.fillMaxWidth())
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun HighlightedText(
    text: String,
    query: String,
    modifier: Modifier = Modifier,
    title: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val highlighted = remember(text, query, colors.secondaryContainer, colors.onSecondaryContainer) {
        buildAnnotatedString {
            append(text)
            findSearchRanges(text, query).forEach { range ->
                addStyle(
                    SpanStyle(
                        background = colors.secondaryContainer,
                        color = colors.onSecondaryContainer,
                        fontWeight = FontWeight.Bold,
                    ),
                    range.first,
                    range.last + 1,
                )
            }
        }
    }
    ContentText(
        highlighted,
        modifier,
        style = if (title) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
        color = colors.onSurface,
        maxLines = if (title) 1 else EXCERPT_LINES,
        overflow = TextOverflow.Ellipsis,
        // The excerpt is what someone wrote; the title is a name. Both start at the row's start edge.
        textAlign = TextAlign.Start,
        direction = if (title) ContentDirection.Label else ContentDirection.Text,
    )
}

@Composable
private fun RecentSearchRow(
    query: String,
    onQuery: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    Row(
        Modifier.widthIn(max = SearchContentWidth).fillMaxWidth().heightIn(min = ControlHeight)
            .clickable(role = Role.Button) { onQuery(query) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
    ) {
        Icon(
            AfshIcon.Schedule.painter(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        ContentText(
            query,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onRemove(query) }) {
            Icon(
                AfshIcon.Close.painter(),
                contentDescription = stringResource(R.string.remove_recent_search, isolate(query)),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Suppress("UnusedPrivateMember") // Invoked by Android Studio preview tooling.
@Preview(showBackground = true)
@Composable
private fun SearchEntryPreview() {
    AfshTheme(dark = false) {
        Column {
            SearchInput(query = "", onQuery = {}, onBack = {})
            SearchContent(SearchUiState(open = true), onQuery = {}, onFilter = {}, onOpen = {}, onRetry = {})
        }
    }
}

@Composable
private fun SearchError(onRetry: () -> Unit) {
    Column(Modifier.widthIn(max = SearchContentWidth).fillMaxWidth()) {
        Text(stringResource(R.string.search_error), color = MaterialTheme.colorScheme.onSurface)
        TextButton(onClick = onRetry) { Text(stringResource(R.string.search_retry)) }
    }
}
