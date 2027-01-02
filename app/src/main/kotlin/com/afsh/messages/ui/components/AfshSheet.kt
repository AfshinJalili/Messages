package com.afsh.messages.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.AfshCorners
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.launch

/**
 * Drag distance and fling velocity thresholds for [AfshSheet]. Higher than Material 3's stock
 * 56 dp / 125 dp/s so small accidental tugs snap back instead of dismissing, while deliberate
 * drags and flicks commit cleanly between detents.
 */
internal val SheetPositionalThreshold = 112.dp
internal val SheetVelocityThresholdPerSec = 400.dp

/**
 * Maximum viewport height fraction a bottom sheet may occupy so sheets keep their rounded top edge
 * and never collide with the status bar. Two-detent sheets (such as the composer attach sheet) use
 * [TwoDetentSheetMaxHeightFraction] (~78%) so neither detent goes full screen.
 */
internal const val DEFAULT_SHEET_MAX_HEIGHT_FRACTION = 0.85f
internal const val TWO_DETENT_SHEET_MAX_HEIGHT_FRACTION = 0.78f

private val DragHandleWidth = 32.dp
private val DragHandleHeight = 4.dp
private val DragHandleTouchWidth = 64.dp
private val DragHandleTouchHeight = 48.dp

/** Target detent when tapping the sheet drag handle. */
@OptIn(ExperimentalMaterial3Api::class)
internal fun nextHandleTarget(current: SheetValue, hasPartiallyExpanded: Boolean): SheetValue = when {
    hasPartiallyExpanded && current == SheetValue.PartiallyExpanded -> SheetValue.Expanded
    hasPartiallyExpanded && current == SheetValue.Expanded -> SheetValue.PartiallyExpanded
    else -> SheetValue.Hidden
}

/** Single home for guarded sheet hide-then-dismiss so handle taps and row actions cannot double-fire. */
@OptIn(ExperimentalMaterial3Api::class)
internal class SheetDismissController(
    private val state: SheetState,
    private val scope: CoroutineScope,
    private val onDismiss: () -> Unit,
) {
    private var dismissing = false

    fun dismissThen(action: () -> Unit = {}) {
        if (dismissing) return
        dismissing = true
        scope.launch {
            try {
                state.hide()
                onDismiss()
                action()
            } finally {
                if (state.isVisible) dismissing = false
            }
        }
    }
}

/**
 * What a sheet's content can do with its sheet. [dismissThen] slides the sheet away first, then
 * dismisses it and runs the action, so a dialog, picker or page opened by the action never opens
 * under the sheet. When the hide is cancelled (the person drags the sheet back up) nothing runs.
 */
class AfshSheetScope internal constructor(
    private val dismissController: SheetDismissController,
    column: ColumnScope,
) : ColumnScope by column {
    fun dismissThen(action: () -> Unit) = dismissController.dismissThen(action)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberAfshSheetState(skipPartiallyExpanded: Boolean): SheetState {
    val density = LocalDensity.current
    val positionalThreshold = remember(density) { { with(density) { SheetPositionalThreshold.toPx() } } }
    val velocityThreshold = remember(density) { { with(density) { SheetVelocityThresholdPerSec.toPx() } } }
    return rememberSaveable(
        skipPartiallyExpanded,
        density,
        saver = Saver(
            save = { it.currentValue },
            restore = { savedValue ->
                val initial = if (skipPartiallyExpanded && savedValue == SheetValue.PartiallyExpanded) {
                    SheetValue.Expanded
                } else {
                    savedValue
                }
                SheetState(
                    skipPartiallyExpanded = skipPartiallyExpanded,
                    positionalThreshold = positionalThreshold,
                    velocityThreshold = velocityThreshold,
                    initialValue = initial,
                )
            },
        ),
    ) {
        SheetState(
            skipPartiallyExpanded = skipPartiallyExpanded,
            positionalThreshold = positionalThreshold,
            velocityThreshold = velocityThreshold,
            initialValue = SheetValue.Hidden,
        )
    }
}

/**
 * Component / sheet: the one frame every bottom sheet in the app is drawn in, the Material 3
 * modal bottom sheet. A 28dp-topped surfaceContainer sheet with tuned drag/fling thresholds,
 * a pill-clipped drag handle, scrim, Back and drag-to-dismiss, and system bar and keyboard insets.
 * [content] goes in a column that scrolls when landscape, split screen or a large font leave
 * less room than it needs.
 *
 * [title] names the pane for TalkBack and tests. It is shown as a titleLarge heading unless
 * [showTitle] is false (the message sheet, whose first line is its own date line).
 * [dimBehind] false drops the scrim, for a sheet whose caller dims the page itself.
 * [skipPartiallyExpanded] true opens directly to the expanded height (default, for short sheets
 * and the message sheet); false lets tall sheets open to the partial detent and snap cleanly to
 * expanded when dragged up.
 * [onLeavingChange] reports true as soon as the sheet heads for hidden (Back, a scrim tap, a drag
 * past its threshold, [AfshSheetScope.dismissThen]) and false if a drag brings it back. [onDismiss]
 * comes only once the slide has fully settled, which is too late for anything that should leave
 * with the sheet (the message sheet's lifted bubble).
 *
 * Rows are [AfshSheetItem]. Do not use `ModalBottomSheet` or `BottomSheetScaffold` directly:
 * `tests/check_sheets.py` fails on them outside this file.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AfshSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    dimBehind: Boolean = true,
    skipPartiallyExpanded: Boolean = true,
    maxHeightFraction: Float = DEFAULT_SHEET_MAX_HEIGHT_FRACTION,
    onLeavingChange: ((Boolean) -> Unit)? = null,
    content: @Composable AfshSheetScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * maxHeightFraction.coerceIn(0.4f, 0.9f)
    val state = rememberAfshSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    val scrollState = rememberScrollState()
    if (onLeavingChange != null) {
        val leavingChange by rememberUpdatedState(onLeavingChange)
        LaunchedEffect(state) {
            // The state starts hidden before it opens; only a hidden target after that means leaving.
            snapshotFlow { state.targetValue == SheetValue.Hidden }
                .dropWhile { it }
                .distinctUntilChanged()
                .collect { leavingChange(it) }
        }
    }
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val dismissController = remember(state, scope) {
        SheetDismissController(state, scope) { currentOnDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = state,
        shape = AfshCorners.Sheet,
        containerColor = colors.surfaceContainer,
        contentColor = colors.onSurface,
        scrimColor = if (dimBehind) Afsh.colors.scrim else Afsh.colors.transparent,
        // Rendered inside the sheet column below so the touch target and ripple clip to a clean pill.
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                // On the content, not the sheet: the stock sheet names its own surface "Bottom sheet".
                .semantics { paneTitle = title },
        ) {
            val nextTarget = nextHandleTarget(state.currentValue, state.hasPartiallyExpandedState)
            val actionLabel = stringResource(
                when (nextTarget) {
                    SheetValue.Expanded -> R.string.sheet_expand
                    SheetValue.PartiallyExpanded -> R.string.sheet_collapse
                    SheetValue.Hidden -> R.string.sheet_dismiss
                },
            )
            SheetDragHandle(
                description = stringResource(R.string.sheet_drag_handle),
                actionLabel = actionLabel,
                onClick = {
                    when (nextHandleTarget(state.currentValue, state.hasPartiallyExpandedState)) {
                        SheetValue.Expanded -> scope.launch { state.expand() }
                        SheetValue.PartiallyExpanded -> scope.launch { state.partialExpand() }
                        SheetValue.Hidden -> dismissController.dismissThen()
                    }
                },
            )
            if (showTitle) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    modifier = Modifier
                        .padding(horizontal = spacing.xxl, vertical = spacing.sm)
                        .semantics { heading() },
                )
            }
            if (scrollState.canScrollBackward) {
                HorizontalDivider(color = colors.outlineVariant)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(bottom = spacing.lg),
            ) {
                val sheetScope = remember(dismissController, this) {
                    AfshSheetScope(dismissController, this)
                }
                sheetScope.content()
            }
        }
    }
}

@Composable
private fun SheetDragHandle(
    description: String,
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Afsh.spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(DragHandleTouchWidth, DragHandleTouchHeight)
                .clip(CircleShape)
                .semantics { contentDescription = description }
                .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.size(DragHandleWidth, DragHandleHeight),
                shape = CircleShape,
                color = colors.outlineVariant,
            ) {}
        }
    }
}

/**
 * One row of a sheet, built on the shared [AfshListRow]: a 24dp leading icon (or 48dp [ListLeadingTile]
 * when [tile] is true), a `titleMedium` label, and an optional `bodySmall` [supporting] line.
 * [danger] draws the icon and label in the error colour (Delete). [trailing] holds a control of the row's own.
 * A null [onClick] leaves only that control to act.
 */
@Composable
fun AfshSheetItem(
    label: String,
    icon: AfshIcon,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    danger: Boolean = false,
    tile: Boolean = false,
    contentLabel: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    val iconTint = if (danger) colors.error else colors.primary
    AfshListRow(
        headline = { if (contentLabel) ContentText(label) else Text(label) },
        supporting = supporting?.let { { Text(it) } },
        leading = {
            if (tile) {
                ListLeadingTile(icon, tint = iconTint)
            } else {
                Icon(icon.painter(), contentDescription = null, modifier = Modifier.size(ListRowTokens.IconSize))
            }
        },
        trailing = trailing,
        headlineColor = if (danger) colors.error else colors.onSurface,
        supportingColor = colors.onSurfaceVariant,
        leadingColor = iconTint,
        contentPadding = PaddingValues(horizontal = spacing.xxl, vertical = spacing.md),
        modifier = if (onClick != null) modifier.clickable(role = Role.Button, onClick = onClick) else modifier,
    )
}

/** At the end of a sheet row that is on already. */
@Composable
internal fun CheckedMark() = Icon(
    AfshIcon.Check.painter(),
    contentDescription = stringResource(R.string.option_on),
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(ListRowTokens.IconSize),
)
