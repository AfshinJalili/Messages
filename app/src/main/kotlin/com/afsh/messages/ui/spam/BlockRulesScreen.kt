package com.afsh.messages.ui.spam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.InfoPanel
import com.afsh.messages.ui.components.NavigationSetting
import com.afsh.messages.ui.components.PageAppBarAction
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.SettingsCard
import com.afsh.messages.ui.components.SwitchSetting

@Immutable
data class BlockRulesUiState(
    val alwaysSpamCount: Int = 0,
    val neverSpamCount: Int = 0,
    val androidBlockedCount: Int = 0,
    val phrases: List<String> = emptyList(),
    val filterEnabled: Boolean = true,
    val unknownNumbers: Boolean = false,
)

/** Everything the spam and blocking menu can ask its activity to do. */
sealed interface BlockRulesEvent {
    data object Back : BlockRulesEvent
    data object OpenNumbers : BlockRulesEvent
    data object OpenPhrases : BlockRulesEvent
    data object MoveRules : BlockRulesEvent
    data object OpenPatterns : BlockRulesEvent
    data class SetFilter(val enabled: Boolean) : BlockRulesEvent
    data class SetUnknownNumbers(val enabled: Boolean) : BlockRulesEvent
    data class AddPhrase(val phrase: String) : BlockRulesEvent
    data class AddPhrases(val phrases: List<String>) : BlockRulesEvent
    data class EditPhrase(val phrase: String) : BlockRulesEvent
    data class RemovePhrase(val phrase: String) : BlockRulesEvent
}

/**
 * Spam and blocking, in two cards by kind of rule. Your rules (senders, phrases, unknown numbers) are lists the
 * person builds and always apply. The automatic filter is one switch, with its detection rules behind it as an
 * advanced page. Counts stand in for the lists, so the page stays short however long they grow.
 */
@Composable
fun BlockRulesScreen(
    state: BlockRulesUiState,
    navigation: PageNavigation?,
    onEvent: (BlockRulesEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** True inside the Settings stack, where the outer scaffold owns navigation and insets. */
    embedded: Boolean = false,
) {
    PageScaffold(
        title = stringResource(R.string.filter_rules),
        modifier = modifier,
        onBack = { onEvent(BlockRulesEvent.Back) },
        navigation = navigation.takeUnless { embedded },
        contentWindowInsets = if (embedded) WindowInsets(0) else null,
        actions = {
            PageAppBarAction(AfshIcon.Share, stringResource(R.string.move_filter_rules), onClick = {
                onEvent(BlockRulesEvent.MoveRules)
            })
        },
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(PageContentPadding),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            InfoPanel(stringResource(R.string.spam_feature_summary))
            SettingsCard(stringResource(R.string.your_rules), note = stringResource(R.string.your_rules_note)) {
                NavigationSetting(
                    stringResource(R.string.filter_senders),
                    onClick = { onEvent(BlockRulesEvent.OpenNumbers) },
                    value = stringResource(R.string.filter_senders_summary),
                )
                NavigationSetting(
                    stringResource(R.string.blocked_phrases),
                    onClick = { onEvent(BlockRulesEvent.OpenPhrases) },
                    value = if (state.phrases.isEmpty()) {
                        stringResource(R.string.blocked_phrases_summary_empty)
                    } else {
                        pluralStringResource(R.plurals.blocked_phrase_count, state.phrases.size, state.phrases.size)
                    },
                )
                SwitchSetting(
                    stringResource(R.string.unknown_numbers),
                    checked = state.unknownNumbers,
                    onCheckedChange = { onEvent(BlockRulesEvent.SetUnknownNumbers(it)) },
                    value = stringResource(R.string.unknown_numbers_summary),
                )
            }
            SettingsCard(stringResource(R.string.automatic_filter)) {
                SwitchSetting(
                    stringResource(R.string.filter_obvious_spam),
                    checked = state.filterEnabled,
                    onCheckedChange = { onEvent(BlockRulesEvent.SetFilter(it)) },
                    value = stringResource(
                        if (state.filterEnabled) R.string.filter_obvious_spam_summary else R.string.filter_obvious_spam_off_summary,
                    ),
                )
                NavigationSetting(
                    stringResource(R.string.spam_patterns),
                    onClick = { onEvent(BlockRulesEvent.OpenPatterns) },
                    value = stringResource(R.string.spam_patterns_card),
                )
            }
        }
    }
}
