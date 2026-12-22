package com.afsh.messages.ui.components

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

/** One row of an [OptionSheet]: what it does, and a line about it such as when that is. */
@Immutable
data class SheetOption<T>(
    val value: T,
    val label: String,
    val icon: AfshIcon,
    val supporting: String? = null,
    /** Already so, for an option that is on or off: a check at the row's end. */
    val checked: Boolean = false,
)

/**
 * Picking one thing to do, where nothing is chosen yet: until when, which folder, which number. Rows with icons in the
 * shared [AfshSheet], as the message sheet has them. A setting with a value now is a [ChoiceDialog].
 */
@Composable
fun <T> OptionSheet(title: String, options: List<SheetOption<T>>, onChoose: (T) -> Unit, onDismiss: () -> Unit) =
    AfshSheet(title = title, onDismiss = onDismiss) {
        options.forEach { option ->
            AfshSheetItem(
                label = option.label,
                icon = option.icon,
                supporting = option.supporting,
                onClick = { dismissThen { onChoose(option.value) } },
                trailing = if (option.checked) ({ CheckedMark() }) else null,
            )
        }
    }

/** An [OptionSheet] from any activity; [onChoose] runs once the sheet has slid away. */
fun <T> Activity.pick(title: String, options: List<SheetOption<T>>, onChoose: (T) -> Unit) = showAfshDialog { dismiss ->
    OptionSheet(title, options, onChoose, onDismiss = dismiss)
}
