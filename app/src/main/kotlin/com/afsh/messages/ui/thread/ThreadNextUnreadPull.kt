package com.afsh.messages.ui.thread

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.MixedLocaleText
import com.afsh.messages.ui.isolate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ARMED_SCALE = 1.1f
private const val CIRCLE_MIN_SCALE = 0.35f
private const val CIRCLE_FADE_END = 0.25f
private const val LABEL_FADE_START = 0.35f
private const val LABEL_FADE_SPAN = 0.35f

private val PullTriggerDistance = 72.dp
private val PullMaxDistance = 180.dp
private val CircleSize = 44.dp
private val IconSize = 24.dp

/** Rubber-band visual pull distance in px for a raw upward overscroll of [rawPullPx]. */
internal fun dampedPullPx(rawPullPx: Float, maxPullPx: Float): Float {
    if (rawPullPx <= 0f || maxPullPx <= 0f) return 0f
    return maxPullPx * (1f - 1f / (1f + rawPullPx / maxPullPx))
}

/** Normalized progress in [0f, 1f] toward arming the next-unread jump. */
internal fun pullProgress(visualPullPx: Float, triggerPx: Float): Float {
    if (triggerPx <= 0f) return 0f
    return (visualPullPx / triggerPx).coerceIn(0f, 1f)
}

/**
 * Pull-up overscroll state at the bottom of a conversation timeline: captures upward drag once the
 * reversed list reaches the newest message, lifts the list 1:1 to open a reveal slot beneath it,
 * gives haptic feedback when the threshold is crossed, and opens the next unread thread on release.
 */
@Stable
internal class NextUnreadPullState(
    private val triggerPx: Float,
    private val maxPullPx: Float,
    private val scope: CoroutineScope,
    private val onHapticTick: () -> Unit,
    /** Opens the next conversation; false when there is none to open. */
    private val onTrigger: () -> Boolean,
) {
    var enabled by mutableStateOf(false)
    private var rawPullPx by mutableFloatStateOf(0f)
    private var wasArmed = false
    private var springJob: Job? = null

    /** Released armed and handed over: the list stays lifted while the next conversation rises over it. */
    private var opened = false

    val visualPullPx: Float get() = dampedPullPx(rawPullPx, maxPullPx)
    val progress: Float get() = pullProgress(visualPullPx, triggerPx)
    val armed: Boolean get() = progress >= 1f
    val listLiftPx: Float get() = visualPullPx

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
            // Unwind an active upward pull before letting the list scroll back into history.
            if (rawPullPx > 0f && available.y > 0f) {
                springJob?.cancel()
                val consume = minOf(available.y, rawPullPx)
                updateRawPull(rawPullPx - consume)
                return Offset(0f, consume)
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
            // Negative available.y means the user dragged up past the bottom of the reversed list.
            if (available.y < 0f) {
                springJob?.cancel()
                updateRawPull(rawPullPx - available.y)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (rawPullPx <= 0f) return Velocity.Zero
            // Opening keeps the list lifted: the next conversation rises over it from there.
            opened = enabled && armed && onTrigger()
            if (!opened) springBack()
            return available
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (rawPullPx > 0f && !opened) springBack()
            return Velocity.Zero
        }
    }

    fun reset() {
        springJob?.cancel()
        rawPullPx = 0f
        wasArmed = false
        opened = false
    }

    private fun updateRawPull(value: Float) {
        rawPullPx = value.coerceAtLeast(0f)
        val nowArmed = armed
        if (nowArmed && !wasArmed) onHapticTick()
        wasArmed = nowArmed
    }

    private fun springBack() {
        springJob?.cancel()
        val start = rawPullPx
        if (start <= 0f) return
        springJob = scope.launch {
            val anim = Animatable(start)
            anim.animateTo(
                0f,
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            ) {
                rawPullPx = value
            }
            wasArmed = false
        }
    }
}

@Composable
internal fun rememberNextUnreadPullState(
    nextUnread: NextUnreadThread?,
    enabled: Boolean,
    onOpenNext: (NextUnreadThread) -> Unit,
): NextUnreadPullState {
    val density = LocalDensity.current
    val triggerPx = with(density) { PullTriggerDistance.toPx() }
    val maxPullPx = with(density) { PullMaxDistance.toPx() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val latestNext by rememberUpdatedState(nextUnread)
    val latestOpen by rememberUpdatedState(onOpenNext)

    val state = remember(triggerPx, maxPullPx, scope) {
        NextUnreadPullState(
            triggerPx = triggerPx,
            maxPullPx = maxPullPx,
            scope = scope,
            onHapticTick = { haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
            onTrigger = { latestNext?.let(latestOpen) != null },
        )
    }
    val active = enabled && nextUnread != null
    LaunchedEffect(state, active) {
        state.enabled = active
        if (!active) state.reset()
    }
    return state
}

/**
 * Telegram-style reveal slot under the lifted timeline: bounded to [visualPullPx] so it never
 * overlaps the last message. A circle grows from below as you pull up, then blooms with the
 * primary accent color once armed, paired with a pill label on `surfaceContainerHigh`.
 */
@Composable
internal fun NextUnreadPullIndicator(
    next: NextUnreadThread,
    progress: Float,
    armed: Boolean,
    visualPullPx: Float,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bloom by animateFloatAsState(
        if (armed) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "next unread bloom",
    )
    val popScale by animateFloatAsState(
        if (armed) ARMED_SCALE else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "next unread pop",
    )
    val iconColor by animateColorAsState(
        if (armed) colors.onPrimary else colors.primary,
        label = "next unread icon",
    )
    val labelColor by animateColorAsState(
        if (armed) colors.onSurface else colors.onSurfaceVariant,
        label = "next unread label",
    )
    val baseCircleColor = colors.surfaceContainerHigh
    val accentColor = colors.primary
    val growScale = CIRCLE_MIN_SCALE + (1f - CIRCLE_MIN_SCALE) * progress
    val circleAlpha = (progress / CIRCLE_FADE_END).coerceIn(0f, 1f)
    val labelAlpha = ((progress - LABEL_FADE_START) / LABEL_FADE_SPAN).coerceIn(0f, 1f)
    val revealHeight = with(LocalDensity.current) { visualPullPx.toDp() }
    val label = if (armed) {
        stringResource(R.string.thread_release_next_unread, isolate(next.title))
    } else {
        stringResource(R.string.thread_pull_next_unread, isolate(next.title))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(revealHeight)
            .clipToBounds()
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Afsh.spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .size(CircleSize)
                    .graphicsLayer {
                        val s = growScale * popScale
                        scaleX = s
                        scaleY = s
                        alpha = circleAlpha
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f
                    drawCircle(color = baseCircleColor, radius = radius)
                    if (bloom > 0f) {
                        drawCircle(color = accentColor, radius = radius * bloom)
                    }
                }
                Icon(
                    AfshIcon.ChevronUp.painter(),
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(IconSize),
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.surfaceContainerHigh,
                contentColor = labelColor,
                modifier = Modifier.graphicsLayer { alpha = labelAlpha },
            ) {
                MixedLocaleText(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = Afsh.spacing.md, vertical = Afsh.spacing.xs),
                )
            }
        }
    }
}
