package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.InboxFolder
import com.afsh.messages.helpers.inOrder
import com.afsh.messages.ui.inbox.FolderEvent
import com.afsh.messages.ui.inbox.InboxUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The person's folders on the inbox's chip row: a hold opens the menu, a drag moves the folder. */
@RunWith(AndroidJUnit4::class)
class FolderChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private fun text(id: Int) = compose.activity.getString(id)

    private val work = InboxFolder(1, "Work")
    private val home = InboxFolder(2, "Home")
    private var state by mutableStateOf(InboxUiState(loading = false, rows = sampleInboxRows, folders = listOf(work, home)))
    private val events = mutableListOf<FolderEvent>()

    private fun show(rtl: Boolean) {
        compose.setContent {
            TestTheme(rtl = rtl) {
                TestInbox(state, onFolder = { event ->
                    events += event
                    if (event is FolderEvent.Reorder) state = state.copy(folders = state.folders.inOrder(event.ids))
                })
            }
        }
        // The folders come after the built-in filters, past the screen's edge.
        compose.onNodeWithText("Home").performScrollTo()
    }

    private fun left(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot().left

    @Test
    fun aHoldOffersRenameAndDelete() {
        show(rtl = false)
        fun hold() = compose.onNodeWithText("Work").performTouchInput { down(center); advanceEventTime(800); up() }
        hold()
        compose.onNodeWithText(text(R.string.rename_folder)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.delete_folder)).performClick()
        assertEquals("A hold is not a tap", listOf<FolderEvent>(FolderEvent.Delete(work)), events)
    }

    @Test
    fun aDragMovesTheFolderPastTheNextOne() = drag(rtl = false)

    @Test
    fun aDragMovesTheFolderPastTheNextOneInPersian() = drag(rtl = true)

    private fun drag(rtl: Boolean) {
        show(rtl)
        val step = Offset(if (rtl) -20f else 20f, 0f)
        val away = compose.onNodeWithText("Home").getUnclippedBoundsInRoot().left - left("Work")
        val steps = with(compose.density) { away.toPx() / step.x }.toInt() + 2
        compose.onNodeWithText("Work").performTouchInput {
            down(center)
            advanceEventTime(800)
            repeat(steps) { moveBy(step) }
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf<FolderEvent>(FolderEvent.Reorder(listOf(2, 1))), events)
        val moved = left("Work") - left("Home")
        assertTrue("Work comes after Home", if (rtl) moved.value < 0 else moved.value > 0)
    }
}
