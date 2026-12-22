package com.afsh.messages.ui.thread

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshSheet
import com.afsh.messages.ui.components.RadioSetting

/** How a group's messages go: an SMS to each person, or one group MMS. [asMms] is how they go now. */
@Composable
fun GroupModeSheet(asMms: Boolean, onChoose: (asMms: Boolean) -> Unit, onDismiss: () -> Unit) =
    AfshSheet(title = stringResource(R.string.group_mode_title), onDismiss = onDismiss) {
        val choose = { asMms: Boolean -> dismissThen { onChoose(asMms) } }
        Column(Modifier.padding(horizontal = Afsh.spacing.xl).selectableGroup()) {
            RadioSetting(
                label = stringResource(R.string.group_mode_sms),
                selected = !asMms,
                value = stringResource(R.string.group_mode_sms_text),
                onClick = { choose(false) },
            )
            RadioSetting(
                label = stringResource(R.string.group_mode_mms),
                selected = asMms,
                value = stringResource(R.string.group_mode_mms_text),
                onClick = { choose(true) },
            )
        }
    }
