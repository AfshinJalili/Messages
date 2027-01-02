package com.afsh.messages.ui.spam

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.helpers.PhraseTopic
import com.afsh.messages.helpers.availablePhraseSuggestions
import com.afsh.messages.helpers.containsBlockedPhrase
import com.afsh.messages.helpers.featuredPhraseSuggestions
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshSheet
import com.afsh.messages.ui.components.ButtonKind
import com.afsh.messages.ui.components.ContentDirection
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.EmptyState
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.SearchField
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.SettingsCard
import com.afsh.messages.ui.components.SendButton
import com.afsh.messages.ui.components.TextAction
import com.afsh.messages.ui.components.TextFieldSlab
import com.afsh.messages.ui.components.fadingScrollEdges
import com.afsh.messages.ui.components.fieldMinHeight

private val PhraseRowHeight = 50.dp

/** From this many phrases on, the page shows a search field above the list. */
private const val PhraseSearchFrom = 10

/**
 * Blocked phrases, on their own page so the list can grow with nothing below it. A few suggestions sit above the
 * list, one tap each; the rest are in a sheet by topic. Adding a number stays with the sender lists.
 */
@Composable
fun BlockedPhrasesScreen(
    phrases: List<String>,
    navigation: PageNavigation?,
    onBack: () -> Unit,
    onAdd: (String) -> Unit,
    onAddAll: (List<String>) -> Unit,
    onEdit: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: Int? = null,
    onDraftChange: () -> Unit = {},
    /** True inside the Settings stack, where the outer scaffold owns navigation and insets. */
    embedded: Boolean = false,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    // The typed phrase waiting to show up in the list; the field clears once it does, not on a suggestion tap.
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(phrases) {
        if (submitted != null && phrases.contains(submitted)) {
            draft = ""
            submitted = null
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val suggestions = remember(phrases) { availablePhraseSuggestions(phrases) }
    val featured = remember(suggestions) { featuredPhraseSuggestions(suggestions) }
    val shown = remember(phrases, query) {
        val unique = phrases.distinct()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            unique
        } else {
            unique.filter { it.contains(trimmed, ignoreCase = true) || containsBlockedPhrase(listOf(trimmed), it) }
        }
    }
    val submit = {
        val phrase = draft.trim()
        if (phrase.isNotEmpty()) {
            submitted = phrase
            onAdd(phrase)
        }
    }
    PageScaffold(
        title = stringResource(R.string.blocked_phrases),
        modifier = modifier,
        onBack = onBack,
        navigation = navigation.takeUnless { embedded },
        contentWindowInsets = if (embedded) WindowInsets(0) else null,
    ) {
        LazyColumn(
            modifier = Modifier.imePadding(),
            contentPadding = PageContentPadding,
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            item(key = "add") {
                PhraseEntry(draft, error, onDraftChange = {
                    draft = it
                    submitted = null
                    onDraftChange()
                }, onSubmit = submit)
            }
            if (featured.isNotEmpty()) {
                item(key = "suggested") {
                    SuggestedPhrases(featured, onAdd = onAdd, onMore = { showAll = true })
                }
            }
            if (phrases.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = AfshIcon.SpamShield,
                        title = stringResource(R.string.no_blocked_phrases),
                        text = stringResource(R.string.no_blocked_phrases_text),
                    )
                }
            } else {
                item(key = "heading") {
                    SectionHeading(stringResource(R.string.your_phrases_count, phrases.size))
                }
                if (phrases.size >= PhraseSearchFrom) {
                    item(key = "search") {
                        SearchField(query, onQuery = { query = it }, hint = stringResource(R.string.search_phrases))
                    }
                }
                items(shown, key = { it }) { phrase ->
                    PhraseRow(phrase, onEdit = { onEdit(phrase) }, onRemove = { onRemove(phrase) })
                }
            }
        }
    }
    if (showAll) {
        PhraseSuggestionsSheet(
            suggestions,
            onAdd = onAdd,
            onAddAll = onAddAll,
            onDismiss = { showAll = false },
        )
    }
}

/** Short mix above the list as a fixed-height horizontal rail so tapping never shifts the list. */
@Composable
private fun SuggestedPhrases(featured: List<String>, onAdd: (String) -> Unit, onMore: () -> Unit) {
    val railScroll = rememberScrollState()
    SettingsCard(stringResource(R.string.phrase_suggestions)) {
        Row(
            Modifier
                .fillMaxWidth()
                .fadingScrollEdges(railScroll)
                .horizontalScroll(railScroll)
                .padding(horizontal = Afsh.spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            featured.forEach { phrase -> SuggestionChip(phrase) { onAdd(phrase) } }
        }
        TextAction(
            stringResource(R.string.more_phrase_suggestions),
            onClick = onMore,
            modifier = Modifier.padding(bottom = Afsh.spacing.xs),
        )
    }
}

/** Every suggestion still worth offering, by topic, each topic with Add all. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhraseSuggestionsSheet(
    suggestions: Map<PhraseTopic, List<String>>,
    onAdd: (String) -> Unit,
    onAddAll: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    AfshSheet(title = stringResource(R.string.phrase_suggestions_title), onDismiss = onDismiss) {
        if (suggestions.isEmpty()) {
            Text(
                stringResource(R.string.phrase_suggestions_done),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Afsh.spacing.xxl, vertical = Afsh.spacing.sm),
            )
        }
        suggestions.forEach { (topic, phrases) ->
            Column(
                Modifier.padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(topic.title()),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = Afsh.spacing.sm)
                            .semantics { heading() },
                    )
                    AfshButton(
                        pluralStringResource(R.plurals.add_all_phrases, phrases.size, phrases.size),
                        onClick = { onAddAll(phrases) },
                        kind = ButtonKind.QUIET,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
                    phrases.forEach { phrase -> SuggestionChip(phrase) { onAdd(phrase) } }
                }
            }
        }
    }
}

@StringRes
private fun PhraseTopic.title() = when (this) {
    PhraseTopic.SALES -> R.string.phrase_topic_sales
    PhraseTopic.PRIZES -> R.string.phrase_topic_prizes
    PhraseTopic.LOANS -> R.string.phrase_topic_loans
    PhraseTopic.BETTING -> R.string.phrase_topic_betting
    PhraseTopic.ADS -> R.string.phrase_topic_ads
}

/** One suggested phrase; a tap adds it, and it leaves the suggestions. */
@Composable
private fun SuggestionChip(phrase: String, onAdd: () -> Unit) {
    val label = stringResource(R.string.add_suggested_phrase, phrase)
    AssistChip(
        onClick = onAdd,
        label = { ContentText(phrase, direction = ContentDirection.Inherit) },
        modifier = Modifier.semantics { contentDescription = label },
        leadingIcon = {
            Icon(AfshIcon.Add.painter(), contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            leadingIconContentColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

@Composable
private fun PhraseEntry(
    draft: String,
    error: Int?,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            TextFieldSlab(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                placeholder = stringResource(R.string.phrase),
                accessibilityLabel = stringResource(R.string.phrase),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                textStyle = MaterialTheme.typography.bodyLarge,
                isError = error != null,
            )
            SendButton(
                AfshIcon.Add,
                stringResource(R.string.add_phrase),
                onClick = onSubmit,
                modifier = Modifier.size(fieldMinHeight()),
                enabled = draft.isNotBlank(),
            )
        }
        if (error != null) {
            Text(
                stringResource(error),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PhraseRow(phrase: String, onEdit: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = PhraseRowHeight)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.edit_phrase), onClick = onEdit),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContentText(
            phrase,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove) {
            Icon(
                AfshIcon.Close.painter(),
                contentDescription = stringResource(R.string.remove_phrase, phrase),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}
