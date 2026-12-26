package com.afsh.messages.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.AfshCorners
import com.afsh.messages.ui.withLabelDirection

private val SettingIconSize = 34.dp
private val SettingIconGlyphSize = 18.dp

/** Tinted badge tone for Settings leading icons. */
enum class SettingIconTone { Accent, Subtle, Danger }

/** Tinted rounded-square leading icon badge (34dp, 10dp radius) used on Settings rows. */
@Composable
fun SettingRowIcon(
    icon: AfshIcon,
    tone: SettingIconTone = SettingIconTone.Accent,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val role = when {
        !enabled -> Afsh.colors.iconSubtle
        tone == SettingIconTone.Accent -> Afsh.colors.iconAccent
        tone == SettingIconTone.Danger -> Afsh.colors.iconDanger
        else -> Afsh.colors.iconSubtle
    }
    Surface(
        modifier = modifier.size(SettingIconSize),
        shape = AfshCorners.SettingIcon,
        color = role.container,
        contentColor = role.content,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon.painter(), contentDescription = null, modifier = Modifier.size(SettingIconGlyphSize))
        }
    }
}

/** Component / section heading: an uppercase meta label above a group of settings. */
@Composable
fun SectionHeading(label: String, modifier: Modifier = Modifier) {
    Text(
        label.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Afsh.spacing.xs, end = Afsh.spacing.xs, top = Afsh.spacing.md, bottom = Afsh.spacing.xs)
            .semantics { heading() },
    )
}

/**
 * Component / settings card: a titled group of setting rows on a surfaceContainer card, for a page whose groups
 * differ in kind (the always-on rules beside the automatic filter). The card's side inset equals the rows' bleed,
 * so a row's ripple reaches the card's edges and its label lines up with the heading. [note] sits at the heading's
 * end, a few words about the whole group ("Always on").
 */
@Composable
fun SettingsCard(
    heading: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    PanelCard(
        colors.surfaceContainer,
        colors.onSurface,
        modifier,
        padding = PaddingValues(start = ListRowTokens.RowBleed, end = ListRowTokens.RowBleed, bottom = spacing.xs),
        spacing = 0.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = spacing.xs, end = spacing.xs, top = spacing.md, bottom = spacing.xs)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                heading.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.primary,
                modifier = Modifier.weight(1f),
            )
            note?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant) }
        }
        content()
    }
}

/**
 * Component / setting list item, built on the shared [AfshListRow]. The row is the touch target; [trailing] holds
 * the disclosure, a switch, a radio, a checkbox or nothing. Rows reach [bleed] past their parent on each side so
 * the ripple fills the page while the label stays aligned with [SectionHeading] (or flush with a dialog's title
 * when [bleed] is [ListRowTokens.DialogBleed]). Inside a [ListGroup] the row is its own surface card instead and
 * [bleed] does not apply.
 */
@Composable
fun SettingItem(
    label: String,
    modifier: Modifier = Modifier,
    icon: AfshIcon? = null,
    iconTone: SettingIconTone = SettingIconTone.Accent,
    value: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    bleed: Dp = ListRowTokens.RowBleed,
    /** Replaces [value] when the second line is user or pattern content that needs [ContentText]. */
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val labelColor = when {
        !enabled -> colors.onSurfaceVariant
        destructive -> colors.error
        else -> colors.onSurface
    }
    val effectiveTone = if (destructive) SettingIconTone.Danger else iconTone
    val row: @Composable (Modifier) -> Unit = { rowModifier ->
        AfshListRow(
            headline = { Text(label) },
            modifier = rowModifier,
            supporting = supporting ?: value?.let {
                { Text(it, style = MaterialTheme.typography.bodySmall.withLabelDirection(it, LocalLayoutDirection.current)) }
            },
            leading = icon?.let {
                { SettingRowIcon(icon = it, tone = effectiveTone, enabled = enabled) }
            },
            trailing = trailing,
            headlineColor = labelColor,
            supportingColor = colors.onSurfaceVariant,
            leadingColor = when {
                !enabled -> colors.onSurfaceVariant
                destructive -> colors.error
                else -> colors.primary
            },
            trailingColor = colors.onSurfaceVariant,
        )
    }
    // In a ListGroup the row is its own surface card, flush with the group's edges, instead of bleeding into the page.
    if (LocalListGroup.current) {
        Surface(color = colors.surface, contentColor = colors.onSurface, shape = MaterialTheme.shapes.extraSmall) { row(modifier) }
    } else {
        row((if (bleed > 0.dp) Modifier.bleed(bleed) else Modifier).then(modifier))
    }
}

/** Lays the content out [horizontal] wider on each side than its parent allows, centred on the same spot. */
private fun Modifier.bleed(horizontal: Dp) = layout { measurable, constraints ->
    val extra = (horizontal * 2).roundToPx()
    val wider = if (constraints.hasBoundedWidth) {
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra)
    } else {
        constraints
    }
    val placeable = measurable.measure(wider)
    val width = (placeable.width - extra).coerceAtLeast(0)
    layout(width, placeable.height) { placeable.placeRelative(-(horizontal.roundToPx()), 0) }
}

/** A row's ripple fills its card in a [ListGroup], and keeps the small row corners on a plain page. */
@Composable
private fun rowShape() = if (LocalListGroup.current) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small

/** A setting that opens a page or sheet. */
@Composable
fun NavigationSetting(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: AfshIcon? = null,
    iconTone: SettingIconTone = SettingIconTone.Accent,
    value: String? = null,
    disclosure: Boolean = true,
    destructive: Boolean = false,
    enabled: Boolean = true,
    disclosureIcon: AfshIcon = AfshIcon.ChevronForward,
    supporting: (@Composable () -> Unit)? = null,
) {
    SettingItem(
        label = label,
        modifier = modifier
            .clip(rowShape())
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        icon = icon,
        iconTone = iconTone,
        value = value,
        supporting = supporting,
        enabled = enabled,
        destructive = destructive,
        trailing = if (disclosure) {
            { Icon(disclosureIcon.painter(), contentDescription = null, modifier = Modifier.size(ListRowTokens.IconSize)) }
        } else {
            null
        },
    )
}

/** A setting with Component / switch. The whole row toggles. */
@Composable
fun SwitchSetting(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: AfshIcon? = null,
    iconTone: SettingIconTone = SettingIconTone.Accent,
    value: String? = null,
    enabled: Boolean = true,
) {
    SettingItem(
        label = label,
        modifier = modifier
            .clip(rowShape())
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        icon = icon,
        iconTone = iconTone,
        value = value,
        enabled = enabled,
    ) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = afshSwitchColors())
    }
}

/** One choice of a group, with Component / radio. */
@Composable
fun RadioSetting(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    bleed: Dp = ListRowTokens.RowBleed,
) {
    SettingItem(
        label = label,
        modifier = modifier
            .clip(rowShape())
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        value = value,
        bleed = bleed,
    ) {
        RadioButton(selected = selected, onClick = null)
    }
}

/** Component / switch: primary track with a surface thumb when on. */
@Composable
fun afshSwitchColors() = with(MaterialTheme.colorScheme) {
    SwitchDefaults.colors(
        checkedTrackColor = primary,
        checkedThumbColor = surfaceContainer,
        checkedBorderColor = primary,
        uncheckedTrackColor = surfaceContainerHigh,
        uncheckedThumbColor = onSurfaceVariant,
        uncheckedBorderColor = outlineVariant,
    )
}
