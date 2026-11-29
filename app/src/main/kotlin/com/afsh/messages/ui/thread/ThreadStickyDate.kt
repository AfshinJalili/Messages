package com.afsh.messages.ui.thread

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.afsh.messages.models.ThreadItem
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.DatePill
import com.afsh.messages.ui.components.appCalendar
import com.afsh.messages.ui.components.threadDayLabel
import kotlinx.coroutines.delay

private const val STICKY_DATE_HIDE_DELAY_MS = 700L
private const val STICKY_DATE_FADE_MS = 180

const val THREAD_STICKY_DATE_TAG = "thread_sticky_date"

/** Space above and below a day row's pill. The sticky geometry reads the pill's position from it. */
private val DayRowPadding: Dp @Composable get() = Afsh.spacing.md

/** Where the sticky pill rests, from the top of the timeline, and the gap kept above the next day's pill. */
private val StickySlot: Dp @Composable get() = Afsh.spacing.sm

/** A day header in the timeline. [StickyDateState.rowAlpha] hides it while the sticky pill stands in for it. */
@Composable
internal fun DayRow(seconds: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val calendar = appCalendar(context)
    val label = remember(seconds, calendar, configuration) { threadDayLabel(context, seconds) }
    Box(modifier.fillMaxWidth().padding(vertical = DayRowPadding), contentAlignment = Alignment.Center) {
        DatePill(label)
    }
}

/** A row on screen: its index in the newest-first list and its top edge and height in px, from the top of the viewport. */
@Immutable
internal data class VisibleRow(val index: Int, val top: Int, val size: Int)

/**
 * The day the sticky pill names. [covers] when that day's own row is on screen at or above the slot, so the sticky
 * pill stands in for it. [push] (zero or negative px) moves the pill up as the next day's pill reaches it.
 */
@Immutable
internal data class StickyDay(val date: Int, val dayIndex: Int, val covers: Boolean, val push: Int)

/**
 * The day at the sticky slot, as in Telegram: a day row takes over the sticky pill once its pill reaches
 * [slotTop], so exactly one pill names the top of the timeline and handing over has no gap. [rows] are the
 * visible rows in any order; a row's pill sits [rowPadding] inside it. Null when no day starts at or above the slot.
 */
internal fun stickyDay(newestFirst: List<ThreadItem>, rows: List<VisibleRow>, slotTop: Int, rowPadding: Int): StickyDay? {
    val dayRows = rows.filter { newestFirst.getOrNull(it.index) is ThreadItem.ThreadDateTime }
    val pinned = dayRows.filter { it.top + rowPadding <= slotTop }.minByOrNull { it.index }
    val dayIndex = pinned?.index ?: run {
        // No day row at the slot: the day of the topmost row, whose own row is above the screen.
        val top = rows.maxOfOrNull { it.index } ?: return null
        val belowSlot = dayRows.mapTo(HashSet()) { it.index }
        (top until newestFirst.size).firstOrNull { it !in belowSlot && newestFirst[it] is ThreadItem.ThreadDateTime }
    } ?: return null
    // The next day's pill pushes this one up and out; it reaches the slot exactly when this one is gone.
    val push = dayRows.filter { it.index < dayIndex }.maxByOrNull { it.index }?.let { next ->
        val pillHeight = next.size - 2 * rowPadding
        minOf(0, next.top + rowPadding - (slotTop + pillHeight + slotTop))
    } ?: 0
    return StickyDay((newestFirst[dayIndex] as ThreadItem.ThreadDateTime).date, dayIndex, covers = pinned != null, push = push)
}

/** The sticky day while scrolling and how visible its pill is; read by the day rows it stands in for. */
@Stable
internal class StickyDateState(private val day: State<StickyDay?>, private val alpha: State<Float>) {
    val current: StickyDay? get() = day.value
    val pillAlpha: Float get() = if (day.value == null) 0f else alpha.value

    /** A day row under the sticky pill fades in as the pill fades out, so the slot never shows two pills. */
    fun rowAlpha(index: Int): Float = if (day.value?.takeIf { it.covers }?.dayIndex == index) 1f - pillAlpha else 1f
}

/** Shown while scrolling and faded out [STICKY_DATE_HIDE_DELAY_MS] after it stops (design board, dates). */
@Composable
internal fun rememberStickyDateState(newestFirst: List<ThreadItem>, listState: LazyListState): StickyDateState {
    val slotTop = with(LocalDensity.current) { StickySlot.roundToPx() }
    val rowPadding = with(LocalDensity.current) { DayRowPadding.roundToPx() }
    val day = remember(newestFirst, slotTop, rowPadding) {
        derivedStateOf {
            val info = listState.layoutInfo
            // Offsets in the reversed list run from the bottom edge.
            val rows = info.visibleItemsInfo.map { VisibleRow(it.index, info.viewportEndOffset - it.offset - it.size, it.size) }
            stickyDay(newestFirst, rows, slotTop, rowPadding)
        }
    }
    var scrolledRecently by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            scrolledRecently = true
        } else {
            delay(STICKY_DATE_HIDE_DELAY_MS)
            scrolledRecently = false
        }
    }
    val alpha = animateFloatAsState(
        if (scrolledRecently) 1f else 0f,
        if (scrolledRecently) snap() else tween(STICKY_DATE_FADE_MS),
        label = "sticky date",
    )
    return remember(day, alpha) { StickyDateState(day, alpha) }
}

/**
 * The floating pill. The push is a translation, and the timeline is drawn after the header, so the slot is
 * clipped: otherwise the outgoing pill paints over the title.
 */
@Composable
internal fun StickyDate(state: StickyDateState, modifier: Modifier = Modifier) {
    // The push and fade change every frame; only the label and presence recompose.
    val date by remember(state) { derivedStateOf { state.current?.date?.takeIf { state.pillAlpha > 0f } } }
    val shown = date ?: return
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val calendar = appCalendar(context)
    Box(modifier.fillMaxWidth().clipToBounds(), contentAlignment = Alignment.TopCenter) {
        DatePill(
            remember(shown, calendar, configuration) { threadDayLabel(context, shown) },
            Modifier
                .padding(top = StickySlot)
                .graphicsLayer {
                    translationY = state.current?.push?.toFloat() ?: 0f
                    alpha = state.pillAlpha
                }
                .testTag(THREAD_STICKY_DATE_TAG),
        )
    }
}
