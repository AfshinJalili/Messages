package com.afsh.messages.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.Avatar
import com.afsh.messages.ui.inbox.InboxRow
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.ltr
import com.afsh.messages.ui.tabular
import com.afsh.messages.ui.withLabelDirection

private const val TWO_LINE_TITLE_SCALE = 1.3f
private const val INLINE_METADATA_SCALE = 1.5f
private val AvatarSize = 50.dp
private val UnreadDotSize = 10.dp
val ConversationRowMaxWidth = 640.dp

/**
 * Component / conversation row. While selecting, the avatar turns into a check. [actions] are the
 * TalkBack equivalents of the row's swipe gestures.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRow(
    row: InboxRow,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: List<CustomAccessibilityAction> = emptyList(),
) {
    val colors = MaterialTheme.colorScheme
    val conversation = row.conversation
    val unread = !conversation.read
    val fontScale = LocalDensity.current.fontScale
    val unreadCount = conversation.unreadCount.coerceAtLeast(1)
    // Only resolve accessibility strings the row actually announces.
    val unreadLabel = if (unread) pluralStringResource(R.plurals.inbox_row_unread, unreadCount, unreadCount) else null
    val mutedLabel = if (row.muted) stringResource(R.string.muted) else null
    val pinnedLabel = if (row.pinned) stringResource(R.string.inbox_section_pinned) else null
    val time = rememberRowTime(conversation.date)
    val description = remember(row.title, unreadLabel, row.draft, conversation.snippet, time, mutedLabel, pinnedLabel) {
        listOfNotNull(
            row.title, unreadLabel, row.draft ?: conversation.snippet, time,
            mutedLabel, pinnedLabel,
        ).joinToString(", ")
    }
    val selectLabel = stringResource(R.string.inbox_select)
    val inlineMetadata = fontScale >= INLINE_METADATA_SCALE
    val titleMaxLines = if (fontScale >= TWO_LINE_TITLE_SCALE) 2 else 1
    val itemColors = ListItemDefaults.colors(
        containerColor = if (selected) colors.secondaryContainer else colors.surface,
    )
    ListItem(
        // The row's own description replaces its parts for TalkBack; the parts stay in the unmerged tree.
        // clearAndSetSemantics must wrap Text, not sit on it — otherwise the title vanishes from the
        // unmerged tree (StateNoticeChecks / TalkBack parts).
        headlineContent = {
            Row(
                Modifier.clearAndSetSemantics { },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
            ) {
                ContentText(
                    conversation.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = titleMaxLines,
                    softWrap = titleMaxLines > 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                row.numberLabel?.let { NumberBadge(it) }
            }
        },
        supportingContent = {
            Column(Modifier.clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs)) {
                if (inlineMetadata) RowMetadata(row, time, inline = true)
                SnippetText(row, unread)
            }
        },
        leadingContent = { RowAvatar(row, selected) },
        trailingContent = if (inlineMetadata) null else ({ Box(Modifier.clearAndSetSemantics { }) { RowMetadata(row, time) } }),
        modifier = modifier
            .widthIn(max = ConversationRowMaxWidth)
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = selectLabel,
            )
            .semantics(mergeDescendants = true) {
                if (selecting) this.selected = selected
                contentDescription = description
                if (!selecting) customActions = actions
            },
        // Square on purpose: the selection fill and the swiped row are full rectangles.
        colors = itemColors,
    )
}

/** While selecting, a selected row's avatar turns into a check. */
@Composable
private fun RowAvatar(row: InboxRow, selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    if (selected) {
        Surface(Modifier.size(AvatarSize), shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
            Box(contentAlignment = Alignment.Center) { Icon(AfshIcon.Check.painter(), null) }
        }
    } else {
        val conversation = row.conversation
        Avatar(conversation.title, conversation.photoUri, conversation.isGroupConversation, AvatarSize)
    }
}

/** The time today, Yesterday, then a compact list date: decision R9. */
@Composable
private fun rememberRowTime(seconds: Int): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val calendar = appCalendar(context)
    return remember(seconds, calendar, configuration) {
        // Someone with no conversation yet, in Forward to.
        if (seconds == 0) "" else conversationListTimestamp(context, seconds * 1000L)
    }
}

@Composable
internal fun SnippetText(row: InboxRow, unread: Boolean) {
    val colors = MaterialTheme.colorScheme
    val draft = row.draft
    val conversation = row.conversation
    when {
        !draft.isNullOrEmpty() -> {
            val label = stringResource(R.string.inbox_draft_label)
            val draftText = remember(label, draft, colors.error) {
                buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.error, fontWeight = FontWeight.Bold)) { append(label) }
                    append(' ')
                    append(isolate(draft))
                }
            }
            ContentText(
                draftText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                // What people wrote keeps its own direction (an English full stop stays at the end in the
                // Persian interface), while the line still starts at the row's start edge.
                textAlign = TextAlign.Start,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                direction = ContentDirection.Text,
                leadingSource = draftText,
            )
        }

        conversation.isScheduled -> {
            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            val calendar = appCalendar(context)
            val time = remember(conversation.date, calendar, configuration) {
                upcomingDayAndTime(context, conversation.date * 1000L)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xs)) {
                Icon(
                    AfshIcon.Schedule.painter(),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    stringResource(R.string.inbox_scheduled_at, time),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        else -> {
            ContentText(
                remember(conversation.snippet) { conversation.snippet.onOneLine() },
                style = MaterialTheme.typography.bodyMedium,
                color = if (unread) colors.onSurface else colors.onSurfaceVariant,
                textAlign = TextAlign.Start,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                direction = ContentDirection.Text,
            )
        }
    }
}

/** A bank's SMS is all short lines: cut at the first one, the row would say little more than "Withdrawal…". */
private fun String.onOneLine() = replace(LINE_BREAKS, " ")

private val LINE_BREAKS = Regex("\\s*\\n\\s*")

/** The last digits of the number, beside the name of someone with a conversation on each of their numbers. */
@Composable
internal fun NumberBadge(digits: String, modifier: Modifier = Modifier) = TextBadge(ltr(digits), modifier)

/** A word or a few digits on a small tinted tile, beside the name or title it qualifies. */
@Composable
internal fun TextBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.tabular(),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = Afsh.spacing.xs),
        )
    }
}

@Composable
private fun RowMetadata(row: InboxRow, time: String, inline: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val unread = !row.conversation.read
    val signals: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            if (row.pinned) SignalIcon(AfshIcon.Pin, filled = true)
            if (row.muted) SignalIcon(if (row.snoozed) AfshIcon.Snooze else AfshIcon.NotificationsOff)
            if (unread) UnreadSignal(row.conversation.unreadCount)
        }
    }
    val timeText: @Composable () -> Unit = {
        // Numeric prior-year dates stay LTR so slashes do not scramble in Persian.
        Text(time, style = MaterialTheme.typography.bodySmall.withLabelDirection(time, LocalLayoutDirection.current), color = colors.onSurfaceVariant, maxLines = 1)
    }
    if (inline) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
            timeText()
            signals()
        }
    } else {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
            timeText()
            signals()
        }
    }
}

@Composable
private fun SignalIcon(icon: AfshIcon, filled: Boolean = false) = Icon(
    icon.painter(filled = filled),
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(16.dp),
)

/** A dot for one unread message, a count badge for more. */
@Composable
private fun UnreadSignal(count: Int) {
    if (count > 1) {
        Badge(containerColor = Afsh.colors.badge.container, contentColor = Afsh.colors.badge.content) {
            Text(String.format(LocalConfiguration.current.locales[0], "%d", count))
        }
    } else {
        Badge(Modifier.size(UnreadDotSize), containerColor = MaterialTheme.colorScheme.primary)
    }
}
