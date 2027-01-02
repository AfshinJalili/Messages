package com.afsh.messages.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.ConversationRow
import com.afsh.messages.ui.components.EmptyState
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.PageSelection
import com.afsh.messages.ui.components.TextAction
import com.afsh.messages.ui.components.afshFieldColors
import com.afsh.messages.ui.components.fieldMinHeight
import com.afsh.messages.ui.inbox.InboxAction
import com.afsh.messages.ui.inbox.InboxRow
import com.afsh.messages.ui.inbox.SectionHeader
import com.afsh.messages.ui.inbox.availableActions
import com.afsh.messages.ui.inbox.section
import com.afsh.messages.ui.inbox.splitForBar
import com.afsh.messages.ui.inbox.toBarAction
import java.util.Calendar

private val LockIconSize = 48.dp

/** [open] once the code was given; until then only the code is asked for. */
data class LockedChatsUiState(
    val open: Boolean = false,
    val loading: Boolean = false,
    val wrongCode: Boolean = false,
    val rows: List<InboxRow> = emptyList(),
    val selected: Set<Long> = emptySet(),
) {
    val selecting get() = selected.isNotEmpty()
    val selectedRows get() = rows.filter { it.threadId in selected }
}

sealed interface LockedChatsEvent {
    data object Back : LockedChatsEvent
    data class Enter(val code: String) : LockedChatsEvent
    data object Forgot : LockedChatsEvent
    data object ChangeCode : LockedChatsEvent
    data class Open(val row: InboxRow) : LockedChatsEvent
    data class ToggleSelection(val row: InboxRow) : LockedChatsEvent
    data object SelectAll : LockedChatsEvent
    data object ClearSelection : LockedChatsEvent
    /** One of [LockedChatActions], on the selected rows. */
    data class Act(val action: InboxAction) : LockedChatsEvent
}

/** What the inbox does with selected rows and a locked chat allows: the rest would name it outside the lock. */
private val LockedChatActions = setOf(
    InboxAction.MARK_UNREAD,
    InboxAction.MARK_READ,
    InboxAction.MUTE,
    InboxAction.UNMUTE,
    InboxAction.PIN,
    InboxAction.UNPIN,
    InboxAction.DELETE,
)

/** The locked conversations, behind their code: a list like the inbox's, with its sections, counts and selection. */
@Composable
fun LockedChatsScreen(
    state: LockedChatsUiState,
    onEvent: (LockedChatsEvent) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
) {
    PageScaffold(
        title = stringResource(R.string.locked_chats),
        onBack = { onEvent(LockedChatsEvent.Back) },
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        selection = if (state.selecting) lockedSelection(state, onEvent) else null,
        actions = {
            if (state.open) {
                TextAction(
                    label = stringResource(R.string.chat_code_change),
                    onClick = { onEvent(LockedChatsEvent.ChangeCode) },
                )
            }
        },
    ) {
        when {
            !state.open -> CodeEntry(state.wrongCode, onEvent)
            state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(PageContentPadding))
            state.rows.isEmpty() -> EmptyState(
                icon = AfshIcon.Lock,
                title = stringResource(R.string.locked_chats_empty),
                text = stringResource(R.string.locked_chats_empty_text),
                modifier = Modifier.padding(PageContentPadding),
            )
            else -> LockedList(state, onEvent)
        }
    }
}

@Composable
private fun lockedSelection(state: LockedChatsUiState, onEvent: (LockedChatsEvent) -> Unit): PageSelection {
    val (bar, overflow) = availableActions(state.selectedRows, archiveAvailable = false)
        .filter { it in LockedChatActions }
        .splitForBar()
    val act = { action: InboxAction -> onEvent(LockedChatsEvent.Act(action)) }
    return PageSelection(
        count = state.selected.size,
        onClear = { onEvent(LockedChatsEvent.ClearSelection) },
        actions = bar.map { it.toBarAction(act) },
        overflow = overflow.map { it.toBarAction(act) },
        onSelectAll = { onEvent(LockedChatsEvent.SelectAll) },
    )
}

@Composable
private fun LockedList(state: LockedChatsUiState, onEvent: (LockedChatsEvent) -> Unit) {
    val sections = remember(state.rows) {
        val now = Calendar.getInstance()
        state.rows.groupBy { it.section(now) }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = Afsh.spacing.xxl)) {
        sections.forEach { (section, rows) ->
            item(key = "section-${section.name}", contentType = "section") {
                SectionHeader(section, Modifier.fillMaxWidth())
            }
            items(rows, key = { it.threadId }, contentType = { "row" }) { row ->
                val toggle = { onEvent(LockedChatsEvent.ToggleSelection(row)) }
                ConversationRow(
                    row = row,
                    selected = row.threadId in state.selected,
                    selecting = state.selecting,
                    onClick = { if (state.selecting) toggle() else onEvent(LockedChatsEvent.Open(row)) },
                    onLongClick = toggle,
                )
            }
        }
    }
}

@Composable
private fun CodeEntry(wrong: Boolean, onEvent: (LockedChatsEvent) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val label = stringResource(R.string.chat_code)
    val enter = { if (code.isNotBlank()) onEvent(LockedChatsEvent.Enter(code)) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier.fillMaxWidth().padding(PageContentPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.lg),
    ) {
        Icon(
            AfshIcon.Lock.painter(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(LockIconSize),
        )
        Text(
            stringResource(R.string.chat_code_enter),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = fieldMinHeight())
                .focusRequester(focus)
                .semantics { contentDescription = label },
            visualTransformation = PasswordVisualTransformation(),
            supportingText = if (wrong) ({ Text(stringResource(R.string.chat_code_wrong)) }) else null,
            isError = wrong,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { enter() }),
            shape = MaterialTheme.shapes.medium,
            colors = afshFieldColors(),
        )
        AfshButton(
            stringResource(R.string.chat_code_open),
            onClick = enter,
            modifier = Modifier.fillMaxWidth(),
            enabled = code.isNotBlank(),
        )
        TextAction(stringResource(R.string.chat_code_forgot), onClick = { onEvent(LockedChatsEvent.Forgot) })
    }
}
