package com.afsh.messages

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.SwipeAction
import com.afsh.messages.ui.inbox.InboxRow
import com.afsh.messages.ui.inbox.InboxUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Swiping an inbox row: a row that leaves goes once and for good, a row that stays has changed before it is back. */
@RunWith(AndroidJUnit4::class)
class SwipeRowChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val everyone = listOf("Mina", "Dad", "Book club", "Sara", "Pharmacy").mapIndexed { index, name ->
        inboxRow(fixtureConversation(index + 1L, name, snippet = "See you on Friday"))
    }
    private var state by mutableStateOf(
        InboxUiState(
            rows = everyone,
            archiveAvailable = true,
            swipeRight = SwipeAction.ARCHIVE,
            swipeLeft = SwipeAction.MUTE,
        ),
    )
    private val swiped = mutableListOf<Pair<Long, SwipeAction>>()
    private val dad = everyone[1]
    private val dadRow get() = compose.onNode(hasContentDescription("Dad", substring = true))

    private fun showInbox() = compose.setContent {
        TestTheme { TestInbox(state, onSwipe = ::onSwipe) }
    }

    private fun onSwipe(row: InboxRow, action: SwipeAction) {
        swiped += row.threadId to action
        val rows = if (action == SwipeAction.MUTE) {
            state.rows.map { if (it.threadId == row.threadId) it.copy(muted = !it.muted) else it }
        } else {
            state.rows - row
        }
        state = state.copy(rows = rows)
    }

    private fun left(): Dp = dadRow.getUnclippedBoundsInRoot().left
    private fun shown() = compose.onAllNodes(hasContentDescription("Dad", substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** The whole row's width: inside a gesture `width` is only what still shows of a row on its way out. */
    private fun rowWidth() = dadRow.fetchSemanticsNode().size.width

    /** Pulls the row [share] of its width, a step a frame, and leaves the finger on it. */
    private fun pull(share: Float, step: () -> Unit = compose.mainClock::advanceTimeByFrame) {
        val stepLength = rowWidth() * share / PULL_STEPS
        dadRow.performTouchInput { down(Offset(if (share > 0) width * EDGE else width * (1 - EDGE), centerY)) }
        repeat(PULL_STEPS) {
            dadRow.performTouchInput { moveBy(Offset(stepLength, 0f)) }
            step()
        }
    }

    @Test
    fun aRowThatLeavesNeverComesBackOnTheWay() {
        showInbox()
        compose.mainClock.autoAdvance = false
        pull(ARCHIVE_PULL)
        dadRow.performTouchInput { up() }
        check(swiped.isEmpty()) { "Archived before the row was out: $swiped" }
        val out = with(compose.density) { rowWidth().toDp() }
        var furthest = left()
        var frames = 0
        while (shown()) {
            val now = left().coerceAtMost(out)
            check(now >= furthest) { "The row went back from $furthest to $now" }
            furthest = now
            check(frames++ < MOST_FRAMES) { "The row is still there at $furthest" }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        check(swiped == listOf(dad.threadId to SwipeAction.ARCHIVE)) { "Swiped $swiped" }

        // Undo: the row is in its place, not where it left, and is not archived again.
        state = state.copy(rows = everyone)
        compose.waitForIdle()
        check(left() == 0.dp) { "The row came back at ${left()}" }
        check(swiped.size == 1) { "Swiped again: $swiped" }
    }

    @Test
    fun aRowThatStaysChangesAsTheFingerLetsGo() {
        showInbox()
        compose.mainClock.autoAdvance = false
        pull(-ARCHIVE_PULL)
        check(swiped.isEmpty()) { "Muted with the finger still down" }
        dadRow.performTouchInput { up() }
        check(swiped == listOf(dad.threadId to SwipeAction.MUTE)) { "Not muted at once: $swiped" }
        check(left() < 0.dp) { "The row is back already" }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        check(left() == 0.dp) { "The row stopped at ${left()}" }
        check(swiped.size == 1) { "Swiped again: $swiped" }
    }

    @Test
    fun aShortPullDoesNothing() {
        showInbox()
        listOf(SHORT_PULL, -SHORT_PULL).forEach { share ->
            pull(share)
            dadRow.performTouchInput { up() }
            compose.waitForIdle()
            check(left() == 0.dp && swiped.isEmpty()) { "At ${left()} after a pull of $share: $swiped" }
        }
    }

    /** For the eye: archive, Undo and mute at their real pace. */
    @Test
    fun theSwipesAreRecorded() = ScreenRecording.of("inbox-swipe") {
        showInbox()
        compose.mainClock.autoAdvance = false
        play(START_MS)
        pull(ARCHIVE_PULL, ::frame)
        dadRow.performTouchInput { up() }
        play(LOOK_MS)
        state = state.copy(rows = everyone)
        play(LOOK_MS)
        pull(-ARCHIVE_PULL, ::frame)
        dadRow.performTouchInput { up() }
        play(LOOK_MS)
        check(swiped.map { it.second } == listOf(SwipeAction.ARCHIVE, SwipeAction.MUTE)) { "Swiped $swiped" }
    }

    /** The test clock runs ahead of the wall clock; a video needs them together. */
    private fun frame() {
        compose.mainClock.advanceTimeByFrame()
        SystemClock.sleep(FRAME_MS)
    }

    private fun play(millis: Long) = repeat((millis / FRAME_MS).toInt()) { frame() }

    private companion object {
        const val PULL_STEPS = 24
        const val EDGE = 0.15f
        const val ARCHIVE_PULL = 0.65f
        const val SHORT_PULL = 0.35f
        const val MOST_FRAMES = 120
        const val FRAME_MS = 16L
        const val START_MS = 800L
        const val LOOK_MS = 1_600L
    }
}
