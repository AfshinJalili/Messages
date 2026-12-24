package com.afsh.messages

import com.afsh.messages.ui.components.AfshIcon
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.commons.extensions.toast
import com.afsh.messages.ui.components.BarAction
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.PageSelection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The shared page app bar and scaffold: title, Back, selection mode, scrolling and RTL, found by role and description. */
@RunWith(AndroidJUnit4::class)
class PageScaffoldChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private fun text(id: Int) = compose.activity.getString(id)
    private val back get() = text(com.afsh.commons.R.string.back)
    private val close get() = text(com.afsh.commons.R.string.close)
    private val selectAll get() = text(com.afsh.commons.R.string.select_all)
    private fun heading(title: String) = compose.onNode(hasText(title) and isHeading())

    private fun page(
        selected: Int = 0,
        direction: LayoutDirection = LayoutDirection.Ltr,
        onBack: () -> Unit = {},
        onClear: () -> Unit = {},
        onSelectAll: () -> Unit = {},
    ) = compose.setContent {
        TestTheme(rtl = direction == LayoutDirection.Rtl) {
            PageScaffold(
                title = "Archive",
                subtitle = "Kept out of the inbox",
                onBack = onBack,
                selection = if (selected > 0) {
                    PageSelection(selected, onClear = onClear, actions = listOf(BarAction("Unarchive", AfshIcon.Inbox) {}), onSelectAll = onSelectAll)
                } else {
                    null
                },
            ) {
                LazyColumn { items(60) { Text("Row $it", Modifier.fillMaxWidth().padding(16.dp)) } }
            }
        }
    }

    @Test
    fun titleIsAHeadingAndBackLeaves() {
        var backs = 0
        page(onBack = { backs++ })
        heading("Archive").assertIsDisplayed()
        compose.onNodeWithText("Kept out of the inbox").assertIsDisplayed()
        compose.onNodeWithContentDescription(back).performClick()
        check(backs == 1) { "Back calls onBack: $backs" }
    }

    @Test
    fun selectionShowsCountWithCloseAndSelectAll() {
        var clears = 0
        var selectAlls = 0
        page(selected = 2, onClear = { clears++ }, onSelectAll = { selectAlls++ })
        heading(compose.activity.quantity(R.plurals.inbox_selected, 2)).assertIsDisplayed()
        check(compose.onAllNodes(hasText("Archive")).fetchSemanticsNodes().isEmpty()) { "The page title gives way to the count" }
        compose.onNodeWithContentDescription(selectAll).performClick()
        check(selectAlls == 1) { "Select all: $selectAlls" }
        compose.onNodeWithContentDescription(close).performClick()
        check(clears == 1) { "Close clears: $clears" }
        compose.onNodeWithContentDescription("Unarchive").assertExists()
    }

    /** Android puts the app's icon on a toast, so inside the app a message is a snackbar. */
    @Test
    fun aToastIsSaidInThePage() {
        page()
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.toast(MESSAGE) }
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodes(hasText(MESSAGE)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(MESSAGE).assertIsDisplayed()
    }

    @Test
    fun aBadgeIsPartOfTheHeading() {
        compose.setContent { TestTheme { PageScaffold(title = "Archive", badge = "Experimental") {} } }
        compose.onNode(hasText("Archive") and hasText("Experimental") and isHeading()).assertIsDisplayed()
    }

    @Test
    fun systemBackClearsSelection() {
        var clears = 0
        var backs = 0
        page(selected = 1, onBack = { backs++ }, onClear = { clears++ })
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        check(clears == 1 && backs == 0) { "Back clears the selection first: clears=$clears backs=$backs" }
    }

    @Test
    fun barStaysWhileThePageScrolls() {
        page()
        val before = heading("Archive").getUnclippedBoundsInRoot()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        val after = heading("Archive").getUnclippedBoundsInRoot()
        check(before == after) { "The pinned bar does not move: $before → $after" }
    }

    @Test
    fun rightToLeftPutsBackAtTheStart() {
        page(direction = LayoutDirection.Rtl)
        val up = compose.onNodeWithContentDescription(back).getUnclippedBoundsInRoot()
        val title = heading("Archive").getUnclippedBoundsInRoot()
        check(up.left > title.right) { "In RTL Back sits right of the title: back=$up title=$title" }
    }

    private companion object {
        const val MESSAGE = "Saved to the phone"
        const val TIMEOUT_MS = 5_000L
    }
}
