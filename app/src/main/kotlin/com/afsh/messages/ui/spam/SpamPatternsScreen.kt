package com.afsh.messages.ui.spam

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.helpers.FilterResult
import com.afsh.messages.helpers.FilterRule
import com.afsh.messages.helpers.FilterVerdict
import com.afsh.messages.helpers.PatternProblem
import com.afsh.messages.helpers.RuleBasedFilter
import com.afsh.messages.helpers.SpamPatternGroup
import com.afsh.messages.helpers.SpamPatterns
import com.afsh.messages.helpers.plainFilterLabels
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AttentionNotice
import com.afsh.messages.ui.components.ButtonKind
import com.afsh.messages.ui.components.ConfirmationDialog
import com.afsh.messages.ui.components.InfoPanel
import com.afsh.messages.ui.components.NavigationSetting
import com.afsh.messages.ui.components.ContentDirection
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.PatternText
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.SettingsCard
import com.afsh.messages.ui.components.TextFieldSlab
import com.afsh.messages.ui.components.TextInputDialog

private val PatternRowHeight = 50.dp

@Immutable
data class SpamPatternsUiState(
    val patterns: SpamPatterns = SpamPatterns.DEFAULT,
    val filterEnabled: Boolean = true,
    val rechecking: Boolean = false,
)

/** Everything the Detection rules pages can ask their activity to do. */
sealed interface SpamPatternsEvent {
    data object Back : SpamPatternsEvent
    data class OpenGroup(val group: SpamPatternGroup) : SpamPatternsEvent
    data class Save(val group: SpamPatternGroup, val index: Int?, val pattern: String) : SpamPatternsEvent
    data class Remove(val group: SpamPatternGroup, val index: Int) : SpamPatternsEvent
    data class ResetGroup(val group: SpamPatternGroup) : SpamPatternsEvent
    data object Reset : SpamPatternsEvent
    data object Recheck : SpamPatternsEvent
}

/**
 * The overview's cards, by what a match does: block on its own, block with company, or keep the message in the
 * inbox. [SpamPatternGroup.PROMO_EMOJI_WEAK] is not listed: the filter never reads it.
 */
private val OverviewCards = listOf(
    R.string.detection_blocks_alone to listOf(SpamPatternGroup.PROMO_STRONG),
    R.string.detection_blocks_together to listOf(SpamPatternGroup.MARKETING, SpamPatternGroup.PROMO_EMOJI, SpamPatternGroup.LINKS),
    R.string.detection_keeps to listOf(SpamPatternGroup.CODE_WORDS, SpamPatternGroup.CODE, SpamPatternGroup.TRANSACTIONAL),
)

private const val OverviewExamples = 4

@StringRes
private fun SpamPatternGroup.title() = when (this) {
    SpamPatternGroup.CODE_WORDS -> R.string.spam_patterns_code_words
    SpamPatternGroup.CODE -> R.string.spam_patterns_code
    SpamPatternGroup.TRANSACTIONAL -> R.string.spam_patterns_transactional
    SpamPatternGroup.LINKS -> R.string.spam_patterns_links
    SpamPatternGroup.MARKETING -> R.string.spam_patterns_marketing
    SpamPatternGroup.PROMO_STRONG -> R.string.spam_patterns_promo_strong
    SpamPatternGroup.PROMO_EMOJI -> R.string.spam_patterns_promo_emoji
    SpamPatternGroup.PROMO_EMOJI_WEAK -> R.string.spam_patterns_promo_emoji_weak
}

@StringRes
private fun SpamPatternGroup.description() = when (this) {
    SpamPatternGroup.CODE_WORDS -> R.string.spam_patterns_code_words_text
    SpamPatternGroup.CODE -> R.string.spam_patterns_code_text
    SpamPatternGroup.TRANSACTIONAL -> R.string.spam_patterns_transactional_text
    SpamPatternGroup.LINKS -> R.string.spam_patterns_links_text
    SpamPatternGroup.MARKETING -> R.string.spam_patterns_marketing_text
    SpamPatternGroup.PROMO_STRONG -> R.string.spam_patterns_promo_strong_text
    SpamPatternGroup.PROMO_EMOJI -> R.string.spam_patterns_promo_emoji_text
    SpamPatternGroup.PROMO_EMOJI_WEAK -> R.string.spam_patterns_promo_emoji_weak_text
}

/** The pattern being edited: [index] is null for a new one. */
private data class Editing(val index: Int?, val current: String)

/**
 * Detection rules: the message tester first, then one card per kind of group, each group a row with a few plain
 * examples. No regex on this page; a group's patterns are one tap further, on [SpamPatternGroupScreen].
 */
@Composable
fun SpamPatternsScreen(
    state: SpamPatternsUiState,
    navigation: PageNavigation,
    snackbarHostState: SnackbarHostState,
    onEvent: (SpamPatternsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var confirmRecheck by rememberSaveable { mutableStateOf(false) }
    PageScaffold(
        title = stringResource(R.string.spam_patterns),
        modifier = modifier,
        onBack = { onEvent(SpamPatternsEvent.Back) },
        navigation = navigation,
        snackbarHostState = snackbarHostState,
    ) {
        LazyColumn(
            Modifier.imePadding(),
            contentPadding = PageContentPadding,
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            if (!state.filterEnabled) {
                item(key = "off") {
                    AttentionNotice(
                        title = stringResource(R.string.spam_patterns_filter_off),
                        detail = stringResource(R.string.spam_patterns_filter_off_text),
                    )
                }
            }
            item(key = "try") { TryMessage(state.patterns) }
            OverviewCards.forEach { (heading, groups) ->
                item(key = "card:$heading") {
                    SettingsCard(stringResource(heading)) {
                        groups.forEach { group -> GroupRow(group, state.patterns[group]) { onEvent(SpamPatternsEvent.OpenGroup(group)) } }
                    }
                }
            }
            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
                    AfshButton(
                        stringResource(if (state.rechecking) R.string.spam_patterns_rechecking else R.string.spam_patterns_recheck),
                        onClick = { confirmRecheck = true },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.SECONDARY,
                        enabled = !state.rechecking,
                    )
                    AfshButton(
                        stringResource(R.string.spam_patterns_reset),
                        onClick = { confirmReset = true },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.QUIET,
                        enabled = state.patterns != SpamPatterns.DEFAULT,
                    )
                }
            }
        }
    }
    if (confirmReset) {
        ConfirmationDialog(
            title = stringResource(R.string.spam_patterns_reset),
            explanation = stringResource(R.string.spam_patterns_reset_text),
            confirmLabel = stringResource(R.string.spam_patterns_reset),
            dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
            onConfirm = {
                confirmReset = false
                onEvent(SpamPatternsEvent.Reset)
            },
            onDismiss = { confirmReset = false },
            destructive = true,
        )
    }
    if (confirmRecheck) {
        ConfirmationDialog(
            title = stringResource(R.string.spam_patterns_recheck),
            explanation = stringResource(R.string.spam_patterns_recheck_text),
            confirmLabel = stringResource(R.string.spam_patterns_recheck),
            dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
            onConfirm = {
                confirmRecheck = false
                onEvent(SpamPatternsEvent.Recheck)
            },
            onDismiss = { confirmRecheck = false },
        )
    }
}

/** One group on the overview: its name, and a few of its words or emojis, or how many patterns it has. */
@Composable
private fun GroupRow(group: SpamPatternGroup, patterns: List<String>, onClick: () -> Unit) {
    val examples = remember(patterns) { plainFilterLabels(patterns).take(OverviewExamples) }
    NavigationSetting(
        stringResource(group.title()),
        onClick = onClick,
        value = if (examples.isEmpty()) pluralStringResource(R.plurals.spam_patterns_count, patterns.size, patterns.size) else null,
        supporting = if (examples.isEmpty()) {
            null
        } else {
            {
                ContentText(
                    examples.joinToString(" · ") { isolate(it) },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    direction = ContentDirection.Inherit,
                )
            }
        },
    )
}

/**
 * One pattern group: what a match does, in a sentence, then its patterns to edit, add or remove. Regex appears
 * only here.
 */
@Composable
fun SpamPatternGroupScreen(
    group: SpamPatternGroup,
    patterns: List<String>,
    navigation: PageNavigation,
    onBack: () -> Unit,
    onEvent: (SpamPatternsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingOpen by rememberSaveable { mutableStateOf(false) }
    var editingIndex by rememberSaveable { mutableIntStateOf(-1) }
    var editingCurrent by rememberSaveable { mutableStateOf("") }
    val editing = if (editingOpen) Editing(editingIndex.takeIf { it >= 0 }, editingCurrent) else null
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    PageScaffold(
        title = stringResource(group.title()),
        modifier = modifier,
        onBack = onBack,
        navigation = navigation,
    ) {
        LazyColumn(
            contentPadding = PageContentPadding,
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
        ) {
            item(key = "about") {
                InfoPanel(stringResource(group.description()), Modifier.padding(bottom = Afsh.spacing.sm))
            }
            itemsIndexed(patterns, key = { index, _ -> "p:$index" }) { index, pattern ->
                PatternRow(
                    pattern,
                    onEdit = {
                        editingIndex = index
                        editingCurrent = pattern
                        editingOpen = true
                    },
                    onRemove = { onEvent(SpamPatternsEvent.Remove(group, index)) },
                )
            }
            item(key = "add") {
                AddPattern {
                    editingIndex = -1
                    editingCurrent = ""
                    editingOpen = true
                }
            }
            item(key = "reset") {
                AfshButton(
                    stringResource(R.string.spam_patterns_reset_group),
                    onClick = { confirmReset = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Afsh.spacing.md),
                    kind = ButtonKind.QUIET,
                    enabled = patterns != SpamPatterns.DEFAULT[group],
                )
            }
        }
    }
    editing?.let { current ->
        val matchesEmpty = stringResource(R.string.spam_patterns_matches_empty)
        TextInputDialog(
            title = stringResource(if (current.index == null) R.string.spam_patterns_add else R.string.spam_patterns_edit),
            current = current.current,
            explanation = stringResource(R.string.spam_patterns_regex_hint),
            confirmLabel = stringResource(R.string.spam_patterns_save),
            dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
            error = {
                when (val problem = SpamPatterns.problem(it)) {
                    is PatternProblem.Invalid -> problem.reason
                    PatternProblem.MatchesEmpty -> matchesEmpty
                    null -> null
                }
            },
            onSave = {
                editingOpen = false
                onEvent(SpamPatternsEvent.Save(group, current.index, it))
            },
            onDismiss = { editingOpen = false },
        )
    }
    if (confirmReset) {
        ConfirmationDialog(
            title = stringResource(R.string.spam_patterns_reset_group),
            explanation = stringResource(R.string.spam_patterns_reset_group_text),
            confirmLabel = stringResource(R.string.spam_patterns_reset_group),
            dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
            onConfirm = {
                confirmReset = false
                onEvent(SpamPatternsEvent.ResetGroup(group))
            },
            onDismiss = { confirmReset = false },
            destructive = true,
        )
    }
}

/** Runs a pasted message through the patterns as they are now and shows the verdict. */
@Composable
private fun TryMessage(patterns: SpamPatterns) {
    var body by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
        SectionHeading(stringResource(R.string.spam_patterns_try))
        TextFieldSlab(
            value = body,
            onValueChange = { body = it },
            placeholder = stringResource(R.string.spam_patterns_try_message),
            singleLine = false,
            textStyle = MaterialTheme.typography.bodyLarge,
        )
        if (body.isNotBlank()) {
            val result = remember(patterns, body) { RuleBasedFilter.explain(patterns, body) }
            val highlight = SpanStyle(
                background = if (result.verdict == FilterVerdict.ALLOW) colors.secondaryContainer else colors.errorContainer,
                color = if (result.verdict == FilterVerdict.ALLOW) colors.onSecondaryContainer else colors.onErrorContainer,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = colors.surfaceContainer,
                    contentColor = colors.onSurface,
                ),
            ) {
                Column(
                    Modifier.padding(Afsh.spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
                ) {
                    Text(
                        stringResource(result.label()),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (result.verdict == FilterVerdict.BLOCK) colors.error else colors.onSurface,
                    )
                    ContentText(
                        remember(body, result, highlight) {
                            buildAnnotatedString {
                                append(body)
                                result.matches
                                    .filter { it.range.first >= 0 && it.range.last < body.length && it.range.first <= it.range.last }
                                    .forEach { addStyle(highlight, it.range.first, it.range.last + 1) }
                            }
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        direction = ContentDirection.Text,
                    )
                }
            }
        }
    }
}

@StringRes
private fun FilterResult.label() = when (rule) {
    FilterRule.ONE_TIME_CODE -> R.string.spam_patterns_result_code
    FilterRule.TRANSACTIONAL -> R.string.spam_patterns_result_transactional
    FilterRule.MARKETING -> R.string.spam_patterns_result_marketing
    null -> R.string.spam_patterns_result_none
}

@Composable
private fun PatternRow(pattern: String, onEdit: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = PatternRowHeight)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.spam_patterns_edit), onClick = onEdit),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PatternText(
            pattern,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove) {
            Icon(
                AfshIcon.Close.painter(),
                contentDescription = stringResource(R.string.spam_patterns_remove, pattern),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AddPattern(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.spam_patterns_add)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
    ) {
        Icon(
            AfshIcon.Add.painter(),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(24.dp),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.primary,
        )
    }
}
