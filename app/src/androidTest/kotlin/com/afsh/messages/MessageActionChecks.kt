package com.afsh.messages

import android.os.SystemClock
import android.provider.Telephony
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.thread.MessageAction
import com.afsh.messages.ui.thread.ThreadEvent
import com.afsh.messages.ui.thread.ThreadSelectionBar
import com.afsh.messages.ui.thread.ThreadTimeline
import com.afsh.messages.ui.thread.ScrollRequest
import com.afsh.messages.ui.thread.ThreadUiState
import com.afsh.messages.ui.thread.linkify
import com.afsh.messages.ui.thread.selectionActions
import com.afsh.messages.ui.thread.splitForBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses in-memory bubbles only. Does not insert, send, or delete provider messages. */
@RunWith(AndroidJUnit4::class)
class MessageActionChecks {
    @get:Rule
    val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun message(id: Long, body: String, scheduled: Boolean = false) = fixtureMessage(
        id, body, threadId = 987654321, date = 1_700_000_000, type = Telephony.Sms.MESSAGE_TYPE_SENT, status = 0,
        address = "", senderName = "Fixture", scheduled = scheduled,
    )

    private fun show(state: ThreadUiState, textScale: Float = 1f, onDim: (Float) -> Unit = {}, onEvent: (ThreadEvent) -> Unit) = compose.setContent {
        AfshTheme(dark = false, textScale = textScale) {
            // The selection bar lives under the timeline, in the composer's frame, as in ThreadActivity.
            Column(Modifier.size(360.dp, 640.dp)) {
                ThreadTimeline(state, SnackbarHostState(), onEvent, Modifier.weight(1f), onDim = onDim)
                ThreadSelectionBar(state, overComposer = false, onEvent)
            }
        }
    }

    /** Android's own Linkify finds the web link; number detection is MessageLinkifierTest's, on the JVM. */
    @Test fun platformLinkifyFindsTheUrlAndKeepsItsDigits() {
        val text = linkify("Use 123456 here or visit https://example.com/123?q=45 today") {}
        val links = text.getLinkAnnotations(0, text.length)
        val url = links.single { it.item is LinkAnnotation.Url }
        assertEquals("https://example.com/123?q=45", (url.item as LinkAnnotation.Url).url)
        val numbers = links.filter { it.item is LinkAnnotation.Clickable }
        assertEquals("Digits inside the URL stay part of the link", listOf("123456"), numbers.map { text.substring(it.start, it.end) })
    }

    @Test fun tapOpensMessageMenuAndForwardActsOnceItCloses() {
        val body = "Your code is 123456. Visit example.com for details."
        val fixture = message(987654321, body)
        val events = mutableListOf<ThreadEvent>()
        show(ThreadUiState(items = listOf(fixture))) { events += it }
        compose.onNode(hasContentDescription(context.getString(R.string.message_delivered), substring = true)).performClick()
        compose.onNode(sheetAction(context.getString(com.afsh.commons.R.string.copy))).assertIsDisplayed()
        compose.onNode(sheetAction(context.getString(com.afsh.commons.R.string.delete))).assertIsDisplayed()
        compose.onNode(sheetAction(context.getString(R.string.star_message))).assertIsDisplayed()
        compose.onNode(sheetAction(context.getString(com.afsh.commons.R.string.share))).assertExists()
        compose.onNode(sheetAction(context.getString(R.string.forward_message))).performClick()
        // The sheet acts only once it has slid away.
        compose.waitUntil(5_000) { events.any { it is ThreadEvent.Act } }
        assertEquals(ThreadEvent.Act(MessageAction.FORWARD, listOf(fixture)), events.filterIsInstance<ThreadEvent.Act>().single())
    }

    @Test fun longPressSelectsOnPlainAndLinkedText() {
        val plain = message(987654323, "A plain message without links")
        val linked = message(987654324, "Code 123456 at example.com today")
        val events = mutableListOf<ThreadEvent>()
        show(ThreadUiState(items = listOf(plain, linked))) { events += it }
        for (fixture in listOf(plain, linked)) {
            events.clear()
            // The last word, since links carry bidi isolates that break a whole-body match.
            compose.onNodeWithText(fixture.body.substringAfterLast(' '), substring = true).performTouchInput { longClick() }
            assertEquals("Long press on \"${fixture.body}\" selects: $events", ThreadEvent.ToggleSelection(fixture), events.lastOrNull())
        }
    }

    @Test fun scrollRequestJumpsToAnOffscreenMessage() {
        val fixtures = (1L..60L).map { id ->
            message(id, if (id == 2L) "Offscreen target message" else "Fixture message $id")
        }
        val events = mutableListOf<ThreadEvent>()
        var state by mutableStateOf(ThreadUiState(items = fixtures))
        val listState = LazyListState()
        compose.setContent {
            AfshTheme(dark = false, textScale = 1f) {
                Box(Modifier.size(360.dp, 640.dp)) { ThreadTimeline(state, SnackbarHostState(), { events += it }, listState = listState) }
            }
        }
        compose.onNodeWithText("Offscreen target message").assertDoesNotExist()
        state = state.copy(scrollRequest = ScrollRequest.ToMessage(7, 2, isMms = false))
        compose.waitForIdle()
        val targetIndex = fixtures.asReversed().indexOfFirst { it.id == 2L }
        val visibleIndices = listState.layoutInfo.visibleItemsInfo.joinToString { it.index.toString() }
        val targetInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        val target = compose.onNodeWithText("Offscreen target message")
        val targetBounds = target.fetchSemanticsNode().boundsInRoot
        val diagnostics = "JumpSettled(7)=${ThreadEvent.JumpSettled(7) in events}; targetIndex=$targetIndex; firstVisible=${listState.firstVisibleItemIndex}; targetOffset=${targetInfo?.offset}; targetSize=${targetInfo?.size}; viewport=${listState.layoutInfo.viewportStartOffset}..${listState.layoutInfo.viewportEndOffset}; targetTextBounds=$targetBounds; visible=[$visibleIndices]"
        assertTrue(
            diagnostics,
            ThreadEvent.JumpSettled(7) in events,
        )
        try {
            target.assertIsDisplayed()
        } catch (failure: AssertionError) {
            throw AssertionError("Scroll request left its target undisplayed. $diagnostics", failure)
        }
    }

    // #308: the lifted bubble (and its shadow and fade) heads home as the sheet starts to slide away, not after the
    // sheet's dismissal settles, when it used to hold at the sheet's resting top over an empty screen. onDim follows
    // the lift, so it must fall well before the sheet leaves the tree.
    // Written on the main thread by onDim, read by the test thread.
    @Volatile private var dim = 0f

    @Test fun liftedBubbleLeavesWithTheSheet() {
        val tall = (1..60).joinToString(" ") { "line $it of a tall message" }
        show(ThreadUiState(items = listOf(message(987654323, tall))), onDim = { dim = it }) {}
        compose.onNode(hasContentDescription(context.getString(R.string.message_delivered), substring = true)).performClick()
        val sheetShown = { compose.onAllNodes(isAnySheet()).fetchSemanticsNodes().isNotEmpty() }
        // Generous wall-clock bounds: CI renders in software, and nothing here depends on how long a frame takes.
        compose.waitUntil(SLOW_DEVICE_MS) { dim == 1f && sheetShown() }
        compose.mainClock.autoAdvance = false
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        // The back key reaches the sheet's window asynchronously, so frames are stepped against a wall-clock bound
        // rather than a frame count. waitForIdle (which does not advance the paused clock) lets onDim's collector run.
        val deadline = SystemClock.elapsedRealtime() + SLOW_DEVICE_MS
        while (dim > 0.5f) {
            assertTrue("The sheet settled while the lifted bubble still held at its resting top", sheetShown())
            assertTrue("The lifted bubble never left", SystemClock.elapsedRealtime() < deadline)
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(SLOW_DEVICE_MS) { dim == 0f && !sheetShown() }
    }

    @Test fun largeTextMenuKeepsLastActionReachable() {
        show(ThreadUiState(items = listOf(message(987654322, "Bottom message"))), textScale = 2.5f) {}
        compose.onNode(hasContentDescription(context.getString(R.string.message_delivered), substring = true)).performClick()
        compose.onNodeWithText(context.getString(com.afsh.commons.R.string.share)).performScrollTo().assertIsDisplayed()
    }

    /** Icon-only: each bar action is found by its TalkBack label, and no label is drawn as text. The rules are ThreadActionRulesTest's. */
    @Test fun selectionBarActionsAreIconsWithLabels() {
        val one = message(1, "First")
        val selectedOne = ThreadUiState(items = listOf(one, message(2, "Second")), selected = setOf(one.getStableId()))
        val (bar, _) = selectionActions(selectedOne).splitForBar()
        show(selectedOne) {}
        bar.forEach {
            compose.onNodeWithContentDescription(context.getString(it.label)).assertIsDisplayed()
            compose.onAllNodesWithText(context.getString(it.label)).assertCountEquals(0)
        }
        compose.onNodeWithContentDescription(context.getString(com.afsh.commons.R.string.more_options)).assertIsDisplayed()
    }

    private companion object {
        const val SLOW_DEVICE_MS = 30_000L
    }
}
