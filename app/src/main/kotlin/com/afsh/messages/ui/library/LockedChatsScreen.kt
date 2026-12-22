package com.afsh.messages.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.afsh.messages.ui.components.TextAction
import com.afsh.messages.ui.components.afshFieldColors
import com.afsh.messages.ui.components.fieldMinHeight
import com.afsh.messages.ui.inbox.InboxRow

private val LockIconSize = 48.dp

/** [open] once the code was given; until then only the code is asked for. */
data class LockedChatsUiState(
    val open: Boolean = false,
    val loading: Boolean = false,
    val wrongCode: Boolean = false,
    val rows: List<InboxRow> = emptyList(),
)

sealed interface LockedChatsEvent {
    data object Back : LockedChatsEvent
    data class Enter(val code: String) : LockedChatsEvent
    data object Forgot : LockedChatsEvent
    data object ChangeCode : LockedChatsEvent
    data class Open(val row: InboxRow) : LockedChatsEvent
}

/** The locked conversations, behind their code. */
@Composable
fun LockedChatsScreen(state: LockedChatsUiState, onEvent: (LockedChatsEvent) -> Unit, modifier: Modifier = Modifier) {
    PageScaffold(
        title = stringResource(R.string.locked_chats),
        onBack = { onEvent(LockedChatsEvent.Back) },
        modifier = modifier,
    ) {
        when {
            !state.open -> CodeEntry(state.wrongCode, onEvent)
            state.loading -> Unit
            state.rows.isEmpty() -> EmptyState(
                icon = AfshIcon.Lock,
                title = stringResource(R.string.locked_chats_empty),
                text = stringResource(R.string.locked_chats_empty_text),
                modifier = Modifier.padding(PageContentPadding),
            )
            else -> LazyColumn {
                items(state.rows, key = { it.threadId }) { row ->
                    val open = { onEvent(LockedChatsEvent.Open(row)) }
                    ConversationRow(row, selected = false, selecting = false, onClick = open, onLongClick = open)
                }
                item(key = "code") {
                    TextAction(
                        stringResource(R.string.chat_code_change),
                        onClick = { onEvent(LockedChatsEvent.ChangeCode) },
                        modifier = Modifier.padding(PageContentPadding),
                    )
                }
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
