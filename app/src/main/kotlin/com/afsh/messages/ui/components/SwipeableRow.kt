package com.afsh.messages.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import com.afsh.messages.ui.Afsh
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// A deliberate half-row drag commits. Flicks do not: the default fling velocity made a short flick
// delete or archive a conversation.
private const val SWIPE_COMMIT_FRACTION = 0.5f
private const val ARMED_ICON_SCALE = 1.25f

/** A swiped-off row that is still in the list after this long was not taken out of it, so it comes back. */
private const val LEAVE_WAIT_MS = 600L

/** How a swipe panel is tinted: errorContainer for destructive, quiet grey, or the swipe-action role. */
enum class SwipeTone { PRIMARY, QUIET, DESTRUCTIVE }

/** What a swipe in one direction does, as the row's panel shows it; [removesRow] when it takes the row off the list. */
@Immutable
data class SwipeGesture(
    @StringRes val label: Int,
    val icon: AfshIcon,
    val tone: SwipeTone,
    val removesRow: Boolean,
)

/** Whether releasing a drag at [offset] commits the action on a row [width] wide. */
internal fun swipeCommits(offset: Float, width: Float): Boolean = width > 0f && abs(offset) >= width * SWIPE_COMMIT_FRACTION

/**
 * The box's directions follow the layout, but swipe settings are physical: true when the finger
 * moved towards the right, null when settled.
 */
internal fun SwipeToDismissBoxValue.towardsRight(rtl: Boolean): Boolean? = when (this) {
    SwipeToDismissBoxValue.StartToEnd -> !rtl
    SwipeToDismissBoxValue.EndToStart -> rtl
    SwipeToDismissBoxValue.Settled -> null
}

/**
 * The Material 3 swipe-to-dismiss box with physical [left] and [right] gestures. [onSwipe] reports
 * whether the finger moved towards the right. A row the gesture removes slides off and [onSwipe] runs once it is
 * out, so the list closes the gap; a row that stays gets [onSwipe] the moment the finger lets go and slides back
 * already changed.
 *
 * When swipe is disabled or both gestures are absent, the Material state machine is skipped so
 * selection mode and empty-gesture rows do not pay for AnchoredDraggable.
 */
@Composable
fun SwipeableRow(
    left: SwipeGesture?,
    right: SwipeGesture?,
    enabled: Boolean,
    onSwipe: (towardsRight: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    if (!enabled || (left == null && right == null)) {
        Row(modifier, content = content)
        return
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    fun gesture(value: SwipeToDismissBoxValue) = when (value.towardsRight(rtl)) {
        true -> right
        false -> left
        null -> null
    }
    val width = remember { mutableFloatStateOf(0f) }
    val state = rememberHalfRowSwipeState({ width.floatValue }) { gesture(it)?.removesRow == true }
    // Avoid calling requireOffset() on settled rows before layout/drag, which throws+catches every scroll frame.
    val armed by remember(state) {
        derivedStateOf {
            state.dismissDirection != SwipeToDismissBoxValue.Settled &&
                swipeCommits(state.offsetOrZero(), width.floatValue)
        }
    }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(armed) {
        if (armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
    }
    val scope = rememberCoroutineScope()
    val act by rememberUpdatedState<(SwipeToDismissBoxValue) -> Unit>({ it.towardsRight(rtl)?.let(onSwipe) })
    // One instance for the row's life: the box reports the same dismissal again to a new one.
    val onDismiss: (SwipeToDismissBoxValue) -> Unit = remember(state) {
        { value ->
            act(value)
            scope.launch {
                delay(LEAVE_WAIT_MS)
                state.reset()
            }
        }
    }
    val onLifted by rememberUpdatedState<() -> Unit>({
        if (armed && gesture(state.dismissDirection)?.removesRow == false) act(state.dismissDirection)
    })
    SwipeToDismissBox(
        state = state,
        modifier = modifier
            .onSizeChanged { width.floatValue = it.width.toFloat() }
            .onLift { onLifted() },
        enableDismissFromStartToEnd = gesture(SwipeToDismissBoxValue.StartToEnd) != null,
        enableDismissFromEndToStart = gesture(SwipeToDismissBoxValue.EndToStart) != null,
        onDismiss = onDismiss,
        backgroundContent = {
            val direction = state.dismissDirection
            // The panel keeps saying what it promised while the row slides back, though the action has already run.
            val shown = remember(direction) { gesture(direction) }
            shown?.let { SwipeBackground(it, armed, alignStart = direction == SwipeToDismissBoxValue.StartToEnd) }
        },
        content = content,
    )
}

/** Runs [act] as the finger leaves the row, before the row itself hears of it. A cancelled gesture is no lift. */
private fun Modifier.onLift(act: () -> Unit) = pointerInput(Unit) { awaitEachGesture { if (awaitLift()) act() } }

/** Waits for the finger to come and go, taking nothing from the drag itself; false when the gesture was cancelled. */
private suspend fun AwaitPointerEventScope.awaitLift(): Boolean {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    while (true) {
        val changes = awaitPointerEvent(PointerEventPass.Initial).changes
        // A cancelled gesture ends in an up that is already consumed.
        if (changes.none { it.pressed }) return changes.none { it.isConsumed }
    }
}

/**
 * Stock state with one veto: only a direction that [removes] the row dismisses it, and only past half the row, so
 * any other release settles back. The deprecated constructor is the only one that can veto a dismiss. Not saved: a
 * row that was swiped off and brought back by Undo must start in its place, not where it left.
 */
@Composable
private fun rememberHalfRowSwipeState(
    width: () -> Float,
    removes: (SwipeToDismissBoxValue) -> Boolean,
): SwipeToDismissBoxState {
    val self = remember { arrayOfNulls<SwipeToDismissBoxState>(1) }
    val density = LocalDensity.current
    val dismisses by rememberUpdatedState(removes)
    return remember(density) {
        @Suppress("DEPRECATION")
        SwipeToDismissBoxState(
            initialValue = SwipeToDismissBoxValue.Settled,
            density = density,
            confirmValueChange = { value ->
                value == SwipeToDismissBoxValue.Settled ||
                    (dismisses(value) && swipeCommits(self[0]?.offsetOrZero() ?: 0f, width()))
            },
            positionalThreshold = { it * SWIPE_COMMIT_FRACTION },
        )
    }.also { self[0] = it }
}

private fun SwipeToDismissBoxState.offsetOrZero() = runCatching { requireOffset() }.getOrDefault(0f)

/** The tonal panel reveals its label only once releasing would commit the action. */
@Composable
private fun SwipeBackground(gesture: SwipeGesture, armed: Boolean, alignStart: Boolean) {
    val colors = MaterialTheme.colorScheme
    val (panel, onPanel) = when (gesture.tone) {
        SwipeTone.DESTRUCTIVE -> colors.errorContainer to colors.error
        SwipeTone.QUIET -> colors.surfaceContainerHigh to colors.onSurfaceVariant
        SwipeTone.PRIMARY -> Afsh.colors.swipeAction.container to Afsh.colors.swipeAction.content
    }
    // Tone is fixed for a gesture; animating color on every swipe frame only burned UI-thread time.
    val scale by animateFloatAsState(
        if (armed) ARMED_ICON_SCALE else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "swipe icon scale",
    )
    Surface(Modifier.fillMaxSize(), color = panel, contentColor = onPanel) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = Afsh.spacing.xxl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md, if (alignStart) Alignment.Start else Alignment.End),
        ) {
            Icon(
                gesture.icon.painter(),
                contentDescription = stringResource(gesture.label),
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            )
            if (armed) Text(stringResource(gesture.label), style = MaterialTheme.typography.labelMedium)
        }
    }
}
