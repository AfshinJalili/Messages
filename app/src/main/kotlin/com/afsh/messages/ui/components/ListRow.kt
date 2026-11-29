package com.afsh.messages.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.lineHeightSp
import kotlin.math.roundToInt

/**
 * Shared geometry for every menu, setting, sheet and destination row in the app.
 * One home so icons, tiles, chevrons and bleed offsets never drift across surfaces.
 */
object ListRowTokens {
    val MinHeight: Dp = 48.dp
    val IconSize: Dp = 24.dp
    val TileSize: Dp = 48.dp
    val TileIconSize: Dp = 24.dp

    /** How far a page-body row reaches past its parent: 16dp row inset minus the 4dp section-heading inset. */
    val RowBleed: Dp = 12.dp

    /** How far a ChoiceDialog row reaches past the dialog content column so labels align flush with the 24dp title. */
    val DialogBleed: Dp = 16.dp
}

/**
 * Shared leading icon tile for hub destination cards (Library, Backup) and rich sheet rows (Attach):
 * a 48dp secondaryContainer rounded-medium surface holding a centered 24dp icon.
 */
@Composable
fun ListLeadingTile(
    icon: AfshIcon,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    Surface(
        modifier = modifier.size(ListRowTokens.TileSize),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = tint,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon.painter(), contentDescription = null, modifier = Modifier.size(ListRowTokens.TileIconSize))
        }
    }
}

private const val SLOT_LEADING = "leading"
private const val SLOT_CONTENT = "content"
private const val SLOT_TRAILING = "trailing"
private const val SINGLE_LINE_RATIO = 1.35f
private const val TILE_CENTER_RATIO = 1.45f

/**
 * The one list-row layout primitive for settings, destination cards, bottom-sheet items and choice rows.
 *
 * Unlike Material 3's stock `ListItem`, which flips both leading and trailing slots from centered to
 * top-snapped as soon as a row hits three lines (causing neighboring rows to jump at Large/XL font or
 * Persian 1.7em leading), [AfshListRow] follows one predictable rule across every font scale and script:
 * - Single-line row: leading, text and trailing are vertically centered.
 * - Multi-line row:
 *   - Leading bare icon (height <= first headline line): centered optically on Headline Line 1.
 *   - Leading tile (height > first headline line): centered on compact 2-line blocks, top-anchored to
 *     Headline Line 1 once the text grows tall at Large/XL font so it never floats mid-paragraph.
 *   - Trailing control (chevron, switch, radio, badge): always vertically centered on the row.
 */
@Composable
fun AfshListRow(
    headline: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supporting: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    headlineStyle: TextStyle = MaterialTheme.typography.titleMedium,
    supportingStyle: TextStyle = MaterialTheme.typography.bodySmall,
    headlineColor: Color = MaterialTheme.colorScheme.onSurface,
    supportingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    leadingColor: Color = MaterialTheme.colorScheme.primary,
    trailingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    minHeight: Dp = ListRowTokens.MinHeight,
    contentPadding: PaddingValues = PaddingValues(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
) {
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val spacing = Afsh.spacing
    val startPadPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).roundToPx() }
    val endPadPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).roundToPx() }
    val topPadPx = with(density) { contentPadding.calculateTopPadding().roundToPx() }
    val bottomPadPx = with(density) { contentPadding.calculateBottomPadding().roundToPx() }
    val slotGapPx = with(density) { spacing.lg.roundToPx() }
    val minHeightPx = with(density) { minHeight.roundToPx() }
    val firstLineHeightPx = with(density) { headlineStyle.lineHeightSp().toPx() }
    val hasSupporting = supporting != null

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            if (leading != null) {
                Box(Modifier.layoutId(SLOT_LEADING)) {
                    CompositionLocalProvider(LocalContentColor provides leadingColor, content = leading)
                }
            }
            Column(
                Modifier.layoutId(SLOT_CONTENT),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs),
            ) {
                CompositionLocalProvider(LocalContentColor provides headlineColor) {
                    ProvideTextStyle(headlineStyle, headline)
                }
                if (supporting != null) {
                    CompositionLocalProvider(LocalContentColor provides supportingColor) {
                        ProvideTextStyle(supportingStyle, supporting)
                    }
                }
            }
            if (trailing != null) {
                Box(Modifier.layoutId(SLOT_TRAILING)) {
                    CompositionLocalProvider(LocalContentColor provides trailingColor, content = trailing)
                }
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val leadingPlaceable = measurables.firstOrNull { it.layoutId == SLOT_LEADING }?.measure(loose)
        val trailingPlaceable = measurables.firstOrNull { it.layoutId == SLOT_TRAILING }?.measure(loose)

        val leadingSpace = if (leadingPlaceable != null) leadingPlaceable.width + slotGapPx else 0
        val trailingSpace = if (trailingPlaceable != null) trailingPlaceable.width + slotGapPx else 0
        val maxContentWidth = (constraints.maxWidth - startPadPx - endPadPx - leadingSpace - trailingSpace).coerceAtLeast(0)
        val contentPlaceable = measurables.first { it.layoutId == SLOT_CONTENT }.measure(
            loose.copy(maxWidth = maxContentWidth),
        )

        val innerHeight = maxOf(
            contentPlaceable.height,
            leadingPlaceable?.height ?: 0,
            trailingPlaceable?.height ?: 0,
        )
        val totalHeight = maxOf(minHeightPx, innerHeight + topPadPx + bottomPadPx)
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            startPadPx + leadingSpace + contentPlaceable.width + trailingSpace + endPadPx
        }

        val isMultiLine = hasSupporting || contentPlaceable.height > firstLineHeightPx * SINGLE_LINE_RATIO
        val contentY = if (isMultiLine) {
            ((totalHeight - contentPlaceable.height) / 2).coerceAtLeast(topPadPx)
        } else {
            (totalHeight - contentPlaceable.height) / 2
        }

        layout(width, totalHeight) {
            var x = startPadPx
            if (leadingPlaceable != null) {
                val leadingY = when {
                    !isMultiLine -> (totalHeight - leadingPlaceable.height) / 2
                    leadingPlaceable.height <= firstLineHeightPx ->
                        contentY + ((firstLineHeightPx - leadingPlaceable.height) / 2f).roundToInt()
                    contentPlaceable.height <= leadingPlaceable.height * TILE_CENTER_RATIO ->
                        (totalHeight - leadingPlaceable.height) / 2
                    else -> contentY
                }
                leadingPlaceable.placeRelative(x, leadingY)
                x += leadingPlaceable.width + slotGapPx
            }
            contentPlaceable.placeRelative(x, contentY)
            if (trailingPlaceable != null) {
                val trailingX = width - endPadPx - trailingPlaceable.width
                val trailingY = (totalHeight - trailingPlaceable.height) / 2
                trailingPlaceable.placeRelative(trailingX, trailingY)
            }
        }
    }
}
