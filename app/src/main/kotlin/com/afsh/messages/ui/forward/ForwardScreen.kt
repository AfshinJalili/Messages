package com.afsh.messages.ui.forward

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshIllustration
import com.afsh.messages.ui.components.ConversationRow
import com.afsh.messages.ui.components.EmptyState
import com.afsh.messages.ui.components.PageAppBarAction
import com.afsh.messages.ui.components.PageCanvas
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.SearchField
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.UpAction
import com.afsh.messages.ui.components.selectionTitle
import com.afsh.messages.ui.inbox.InboxRow

/**
 * Forward to: the inbox's own list with the search over it. A tap opens that conversation, which asks before it
 * sends. A long press, or Choose several, ticks rows instead, and one button sends to all of them.
 */
@Composable
fun ForwardScreen(state: ForwardUiState, onEvent: (ForwardEvent) -> Unit, modifier: Modifier = Modifier) {
    val stop = { onEvent(ForwardEvent.StopChoosing) }
    val sendBar = @Composable { SendBar(state.chosen.size) { onEvent(ForwardEvent.SendToChosen) } }
    BackHandler(enabled = state.choosing, onBack = stop)
    PageScaffold(
        title = if (state.choosing) selectionTitle(state.chosen.size) else stringResource(R.string.forward_to),
        onBack = if (state.choosing) stop else ({ onEvent(ForwardEvent.Back) }),
        upAction = if (state.choosing) UpAction.CLOSE else UpAction.BACK,
        actions = {
            if (!state.choosing) {
                PageAppBarAction(
                    AfshIcon.Checklist,
                    stringResource(R.string.forward_choose_several),
                    onClick = { onEvent(ForwardEvent.ChooseSeveral) },
                )
            }
        },
        bottomBar = sendBar.takeIf { state.choosing },
        modifier = modifier,
    ) {
        Column(if (state.choosing) Modifier else Modifier.imePadding()) {
            SearchField(
                query = state.query,
                onQuery = { onEvent(ForwardEvent.Search(it)) },
                hint = stringResource(R.string.name_or_phone_number),
                modifier = Modifier.padding(horizontal = Afsh.spacing.xl, vertical = Afsh.spacing.sm),
            )
            when {
                state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Afsh.spacing.xl))
                state.chats.isEmpty() && state.contacts.isEmpty() -> EmptyState(
                    illustration = AfshIllustration.EmptySearch,
                    title = stringResource(R.string.search_no_matches),
                    text = stringResource(R.string.search_empty_hint),
                )
                else -> LazyColumn(contentPadding = PaddingValues(bottom = Afsh.spacing.xxl)) {
                    targets(state.chats, state, onEvent)
                    if (state.contacts.isNotEmpty()) {
                        item(key = "contacts") {
                            SectionHeading(
                                stringResource(R.string.contacts),
                                Modifier.padding(horizontal = Afsh.spacing.xl),
                            )
                        }
                        targets(state.contacts, state, onEvent)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.targets(rows: List<InboxRow>, state: ForwardUiState, onEvent: (ForwardEvent) -> Unit) =
    items(rows, key = { it.threadId }) { row ->
        ConversationRow(
            row,
            selected = state.isChosen(row),
            selecting = state.choosing,
            onClick = { onEvent(if (state.choosing) ForwardEvent.Toggle(row) else ForwardEvent.Open(row)) },
            onLongClick = { onEvent(ForwardEvent.Toggle(row)) },
        )
    }

@Composable
private fun SendBar(count: Int, onSend: () -> Unit) = Box(
    Modifier
        .background(PageCanvas.SURFACE.color)
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        .padding(horizontal = Afsh.spacing.xl, vertical = Afsh.spacing.md),
) {
    AfshButton(
        pluralStringResource(R.plurals.forward_send_to, count, count),
        onClick = onSend,
        modifier = Modifier.fillMaxWidth(),
        enabled = count > 0,
    )
}
