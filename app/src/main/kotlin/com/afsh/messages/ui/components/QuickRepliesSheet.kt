package com.afsh.messages.ui.components

import android.app.Activity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.afsh.messages.R
import com.afsh.messages.helpers.quickReplies
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.ContentFontVisualTransformation
import com.afsh.messages.ui.forFieldContent
import com.afsh.messages.ui.isolate

/** The ready replies: tap one to use it, take one away, or write another. The one place they are kept. */
@Composable
fun QuickRepliesSheet(
    replies: List<String>,
    onChange: (List<String>) -> Unit,
    onUse: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) = AfshSheet(title = stringResource(R.string.quick_replies), onDismiss = onDismiss) {
    replies.forEach { reply ->
        AfshSheetItem(
            label = reply,
            icon = AfshIcon.QuickReply,
            onClick = onUse?.let { use -> { dismissThen { use(reply) } } },
            contentLabel = true,
            trailing = {
                IconButton(onClick = { onChange(replies - reply) }) {
                    Icon(
                        AfshIcon.Close.painter(),
                        contentDescription = stringResource(R.string.quick_reply_remove, isolate(reply)),
                    )
                }
            },
        )
    }
    NewReplyField { reply -> if (reply !in replies) onChange(replies + reply) }
}

@Composable
private fun NewReplyField(onAdd: (String) -> Unit) {
    var new by rememberSaveable { mutableStateOf("") }
    val add = {
        if (new.isNotBlank()) onAdd(new.trim())
        new = ""
    }
    OutlinedTextField(
        value = new,
        onValueChange = { new = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Afsh.spacing.xxl, vertical = Afsh.spacing.sm)
            .heightIn(min = fieldMinHeight()),
        textStyle = MaterialTheme.typography.bodyLarge.forFieldContent(new),
        visualTransformation = ContentFontVisualTransformation,
        placeholder = { Text(stringResource(R.string.quick_reply_new)) },
        trailingIcon = {
            IconButton(onClick = add, enabled = new.isNotBlank()) {
                Icon(AfshIcon.Add.painter(), contentDescription = stringResource(R.string.quick_reply_new))
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = afshFieldColors(),
    )
}

/**
 * [QuickRepliesSheet] from any activity; [onUse] gets the chosen reply, or is null where there is nowhere to put it.
 */
fun Activity.showQuickReplies(onUse: ((String) -> Unit)? = null) = showAfshDialog { dismiss ->
    var replies by remember { mutableStateOf(quickReplies) }
    QuickRepliesSheet(
        replies = replies,
        onChange = {
            replies = it
            quickReplies = it
        },
        onUse = onUse,
        onDismiss = dismiss,
    )
}
