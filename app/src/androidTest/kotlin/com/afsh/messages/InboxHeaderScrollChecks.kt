package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.InboxFilter
import com.afsh.messages.ui.inbox.InboxUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * D01 / 80: the inbox header follows the finger, settles when let go, comes back on any scroll
 * up, stays open while selecting, and keeps its collapse across a restore. Checks only where the
 * search field sits, never how the header is built.
 */
@RunWith(AndroidJUnit4::class)
class InboxHeaderScrollChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private fun text(id: Int) = compose.activity.getString(id)

    private val rows = (1..40L).map { inboxRow(fixtureConversation(it, "Person $it", snippet = "Message $it", phone = "55501$it")) }

    private fun fieldTop(): Dp = compose.onNodeWithText(text(R.string.inbox_search_hint), useUnmergedTree = true).getUnclippedBoundsInRoot().top

    private fun selectAllTop(): Dp =
        compose.onNodeWithText(text(com.afsh.commons.R.string.select_all), useUnmergedTree = true).getUnclippedBoundsInRoot().top

    private fun near(a: Dp, b: Dp) = abs((a - b).value) < 1f

    // Up the middle of the list: the root's bottom edge is the navigation bar, which does not scroll.
    private fun androidx.compose.ui.test.TouchInjectionScope.scrollList() = swipeUp(startY = centerY + 300f, endY = centerY - 300f)

    private fun settle() {
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }

    @androidx.compose.runtime.Composable
    private fun Inbox(state: InboxUiState) {
        DesignVariantContent(DesignVariant.LIGHT) {
            TestInbox(state)
        }
    }

    @Test
    fun headerFollowsTheScroll() {
        compose.setContent { Inbox(InboxUiState(rows = rows)) }
        val open = fieldTop()
        // Mid-drag, before letting go: a few pixels of finger move the field by the same few pixels.
        compose.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(0f, -viewConfiguration.touchSlop - 1f))
            moveBy(Offset(0f, -30f))
        }
        compose.waitForIdle()
        val mid = fieldTop()
        check(mid < open && open - mid < Dp(40f)) { "Mid-drag the header moves with the finger: $open → $mid" }
        // Held still before letting go, so there is no fling: the header settles to the nearer state.
        compose.onRoot().performTouchInput {
            moveBy(Offset.Zero, delayMillis = 200)
            up()
        }
        settle()
        check(near(fieldTop(), open)) { "A header let go near open settles open" }

        compose.onRoot().performTouchInput { scrollList() }
        settle()
        check(fieldTop() < open - Dp(20f)) { "A full swipe up collapses the header" }
        Screenshots.capture("80-band-collapsed")
        // On the list, not the header: a finger moving down there scrolls the list up.
        compose.onRoot().performTouchInput { swipeDown(startY = centerY - 200f, endY = centerY + 600f) }
        settle()
        check(near(fieldTop(), open)) { "Scrolling up brings the header back" }
    }

    @Test
    fun selectingOpensTheHeaderAndKeepsItOpen() {
        var state by mutableStateOf(InboxUiState(rows = rows, selected = setOf(1L)))
        compose.setContent { Inbox(state) }
        val open = selectAllTop()

        state = state.copy(selected = emptySet())
        settle()
        compose.onRoot().performTouchInput { scrollList() }
        settle()
        check(fieldTop() < open - Dp(20f)) { "The header collapsed before selecting" }

        state = state.copy(selected = setOf(1L))
        settle()
        check(near(selectAllTop(), open)) { "Selecting opens the header: $open → ${selectAllTop()}" }
        compose.onRoot().performTouchInput { scrollList() }
        settle()
        check(near(selectAllTop(), open)) { "While selecting, scrolling leaves the header open" }
    }

    @Test
    fun collapseSurvivesARestore() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Inbox(InboxUiState(rows = rows)) }
        val open = fieldTop()
        compose.onRoot().performTouchInput { scrollList() }
        settle()
        val collapsed = fieldTop()
        check(collapsed < open - Dp(20f)) { "The header collapsed before the restore" }

        restoration.emulateSavedInstanceStateRestore()
        settle()
        check(near(fieldTop(), collapsed)) { "A restored inbox keeps its collapse: $collapsed → ${fieldTop()}" }
    }

    /**
     * A page that overflows only while the header is open (an empty filter with its illustration): collapsing
     * the header makes it fit, so "can the list scroll" turns false mid-collapse. The header must still follow
     * the finger and come back. The window height decides whether a page lands in that range, so this walks
     * heights in steps smaller than the header's collapsible part: at least one of them does.
     */
    @Test
    fun aPageThatFitsOnceCollapsedStillBringsTheHeaderBack() {
        var height by mutableStateOf(MIN_HEIGHT.dp)
        compose.setContent {
            // Top-aligned and allowed past the window, so the tall heights still keep the header on screen.
            Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(height)) {
                Inbox(InboxUiState(filter = InboxFilter.UNREAD))
            }
        }
        var collapsedAt: Int? = null
        for (dp in MIN_HEIGHT..MAX_HEIGHT step HEIGHT_STEP) {
            height = dp.dp
            settle()
            val open = fieldTop()
            compose.onRoot().performTouchInput { scrollList() }
            settle()
            if (fieldTop() < open - Dp(20f)) collapsedAt = dp
            compose.onRoot().performTouchInput { swipeDown(startY = centerY - 200f, endY = centerY + 600f) }
            settle()
            check(near(fieldTop(), open)) { "At ${dp}dp, scrolling back up brings the header back: $open → ${fieldTop()}" }
        }
        checkNotNull(collapsedAt) { "No height between $MIN_HEIGHT and ${MAX_HEIGHT}dp let the empty page collapse the header" }
    }

    private companion object {
        // The window's middle must fall on the list at the shortest height; the tallest is past any phone's window.
        const val MIN_HEIGHT = 600
        const val MAX_HEIGHT = 1200
        // Smaller than the header's collapsible part (subtitle and search field), so no height range is skipped.
        const val HEIGHT_STEP = 40
    }
}
