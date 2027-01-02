package com.afsh.messages.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.Avatar

private val ActionPillHeight = 40.dp
private val DetailRowHeight = 40.dp

/** The identity card of 09 and 14, on a Material 3 [Card]: avatar, the name in title-lg, and one line about it. */
@Composable
fun IdentityCard(
    name: String,
    detail: String,
    modifier: Modifier = Modifier,
    photoUri: String = "",
    isGroup: Boolean = false,
    avatarSize: Dp = 60.dp,
) {
    val colors = MaterialTheme.colorScheme
    PanelCard(
        colors.surfaceContainer,
        colors.onSurface,
        modifier,
        padding = PaddingValues(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.xl),
        spacing = Afsh.spacing.sm,
    ) {
        Avatar(name, photoUri, isGroup, size = avatarSize)
        ContentText(
            name,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = MaterialTheme.typography.headlineSmall.fontSize,
                fontWeight = FontWeight.ExtraBold,
            ),
            modifier = Modifier.semantics { heading() },
        )
        if (detail.isNotEmpty()) {
            ContentText(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

/**
 * 09's quick actions: a secondaryContainer pill holding the icon, with its short label below. The pill and the label
 * are one button (the label is its TalkBack name); the ripple stays on the pill. Share a row with weight: the pill
 * fills its share, so three or four fit at 390dp, and a long or large-font label wraps under its own pill.
 */
@Composable
fun ActionPill(icon: AfshIcon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ActionPillHeight)
                .clip(CircleShape)
                .indication(interaction, ripple()),
            shape = CircleShape,
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon.painter(), contentDescription = null, modifier = Modifier.size(ListRowTokens.IconSize))
            }
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurface, textAlign = TextAlign.Center)
    }
}

/**
 * 13's fact rows: the label on the start, the value in bold on the end. Long values wrap. Custom: Material 3's
 * [androidx.compose.material3.ListItem] puts trailing content in a fixed slot, so a long value could not wrap at the end.
 */
@Composable
fun DetailRow(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = DetailRowHeight)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        ContentText(
            value,
            // Names and numbers keep their own order; the column still ends at the row's end.
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 14's contact fields: an uppercase caption over the value. [onClick] makes the field an action (call, email).
 * Custom: it lines up with the identity card's 4dp text inset, which Material 3's 16dp list item inset would break.
 */
@Composable
fun LabeledField(label: String, value: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = Afsh.spacing.xs, vertical = Afsh.spacing.md),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        ContentText(value, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
    }
}
