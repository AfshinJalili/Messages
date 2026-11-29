package com.afsh.messages.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Component / overflow menu: the one Material 3 dropdown frame every overflow menu in the app uses
 * (thread top bar, selection bar, media viewer). Never import `DropdownMenu` or `DropdownMenuItem`
 * outside this file; `tests/check_menus.py` fails on raw dropdown menus elsewhere.
 */
@Composable
fun AfshDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        content = content,
    )
}

/**
 * One action in an [AfshDropdownMenu]: always carries a 24dp leading [icon], a `bodyMedium` [label],
 * at least a 48dp touch target, and the error role when [destructive] is true.
 */
@Composable
fun AfshMenuItem(
    label: String,
    icon: AfshIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(icon.painter(), contentDescription = null, modifier = Modifier.size(ListRowTokens.IconSize)) },
        modifier = modifier.heightIn(min = ListRowTokens.MinHeight),
        colors = MenuDefaults.itemColors(
            textColor = if (destructive) colors.error else colors.onSurface,
            leadingIconColor = if (destructive) colors.error else colors.onSurfaceVariant,
        ),
        onClick = onClick,
    )
}
