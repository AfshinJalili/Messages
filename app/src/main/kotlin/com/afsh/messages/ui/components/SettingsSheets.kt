package com.afsh.messages.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.withLabelDirection

private val PickerBorderWidth = 1.dp
private val PickerSelectedBorderWidth = 1.5.dp
private val CheckBadgeSize = 22.dp
private val CheckBadgeIconSize = 14.dp
private val CheckRingBorderWidth = 1.5.dp

/** One selectable card in [SettingsBottomSheetPicker]. */
@Immutable
data class PickerOption<T>(
    val value: T,
    val title: String,
    val subtitle: String? = null,
)

/**
 * Modern thumb-reachable Material 3 bottom sheet picker built on [AfshSheet].
 * Shows rounded option cards with optional subtitle and a circular primary check badge,
 * dismissing cleanly on selection.
 */
@Composable
fun <T> SettingsBottomSheetPicker(
    title: String,
    options: List<PickerOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val layout = LocalLayoutDirection.current
    var acted by remember { mutableStateOf(false) }

    AfshSheet(title = title, onDismiss = onDismiss) {
        val sheet = this
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .padding(horizontal = Afsh.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            options.forEach { option ->
                val isSelected = option.value == selected
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) Afsh.colors.optionSelected.container else colors.surface,
                    contentColor = colors.onSurface,
                    border = BorderStroke(
                        width = if (isSelected) PickerSelectedBorderWidth else PickerBorderWidth,
                        color = if (isSelected) Afsh.colors.optionSelectedBorder else Afsh.colors.subtleBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = {
                                if (!acted) {
                                    acted = true
                                    onSelect(option.value)
                                    sheet.dismissThen {}
                                }
                            },
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
                        ) {
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.titleMedium
                                    .withLabelDirection(option.title, layout)
                                    .copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                                color = colors.onSurface,
                            )
                            option.subtitle?.let { detail ->
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall.withLabelDirection(detail, layout),
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                        PickerCheckBadge(selected = isSelected)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerCheckBadge(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    if (selected) {
        Surface(
            shape = CircleShape,
            color = colors.primary,
            contentColor = colors.onPrimary,
            modifier = Modifier.size(CheckBadgeSize),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    AfshIcon.Check.painter(),
                    contentDescription = null,
                    modifier = Modifier.size(CheckBadgeIconSize),
                )
            }
        }
    } else {
        Surface(
            shape = CircleShape,
            color = Afsh.colors.transparent,
            border = BorderStroke(CheckRingBorderWidth, colors.outlineVariant),
            modifier = Modifier.size(CheckBadgeSize),
        ) {}
    }
}

/**
 * Thumb-reachable confirmation bottom sheet built on [AfshSheet], used for destructive and
 * confirmable Settings actions (Empty Recycle Bin, Clear recent searches, Delete old codes).
 */
@Composable
fun ConfirmationSheet(
    title: String,
    explanation: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    var acted by remember { mutableStateOf(false) }

    AfshSheet(title = title, onDismiss = onDismiss) {
        val sheet = this
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Afsh.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Afsh.spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
            ) {
                AfshButton(
                    label = dismissLabel,
                    onClick = { sheet.dismissThen {} },
                    kind = ButtonKind.QUIET,
                    modifier = Modifier.weight(1f),
                )
                AfshButton(
                    label = confirmLabel,
                    onClick = {
                        if (!acted) {
                            acted = true
                            onConfirm()
                            sheet.dismissThen {}
                        }
                    },
                    kind = if (destructive) ButtonKind.DANGER else ButtonKind.PRIMARY,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
