package com.afsh.messages.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.AfshCorners

private val SegmentBorderWidth = 1.dp
private const val SEGMENT_COLOR_DURATION_MS = 160

/**
 * Inline 1-tap segmented pill control for compact 2–3 option settings (zero modal popups).
 * Renders a full-width pill directly below the row label with smooth color animation.
 */
@Composable
fun <T> SegmentedSetting(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    icon: AfshIcon? = null,
    iconTone: SettingIconTone = SettingIconTone.Accent,
    supporting: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.lg),
            ) {
                if (icon != null) {
                    SettingRowIcon(icon = icon, tone = iconTone)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
                ) {
                    Text(label, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    if (supporting != null) {
                        Text(supporting, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            Surface(
                color = colors.surfaceContainerLow,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(SegmentBorderWidth, Afsh.colors.subtleBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .padding(Afsh.spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
                ) {
                    options.forEach { (value, optionLabel) ->
                        val isSelected = value == selected
                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) Afsh.colors.selected.container else Afsh.colors.transparent,
                            animationSpec = tween(durationMillis = SEGMENT_COLOR_DURATION_MS),
                            label = "segment_bg",
                        )
                        val fgColor by animateColorAsState(
                            targetValue = if (isSelected) Afsh.colors.selected.content else colors.onSurfaceVariant,
                            animationSpec = tween(durationMillis = SEGMENT_COLOR_DURATION_MS),
                            label = "segment_fg",
                        )
                        Surface(
                            color = bgColor,
                            contentColor = fgColor,
                            shape = AfshCorners.Segment,
                            border = if (isSelected) {
                                BorderStroke(SegmentBorderWidth, Afsh.colors.optionSelectedBorder)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = ListRowTokens.MinHeight)
                                .clip(AfshCorners.Segment)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(value) },
                                ),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = Afsh.spacing.xs, vertical = Afsh.spacing.sm),
                            ) {
                                Text(
                                    text = optionLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (LocalListGroup.current) {
        Surface(color = colors.surface, contentColor = colors.onSurface, shape = MaterialTheme.shapes.extraSmall) {
            content()
        }
    } else {
        content()
    }
}
