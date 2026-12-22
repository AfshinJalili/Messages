package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.ui.forward.ForwardEvent
import com.afsh.messages.ui.forward.ForwardScreen
import com.afsh.messages.ui.forward.ForwardUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Forward to: the inbox's rows, one tap for one conversation, ticks for several. */
@RunWith(AndroidJUnit4::class)
class ForwardChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val mina = sampleInboxRows[0]
    private val dad = sampleInboxRows[1]
    private var state by mutableStateOf(ForwardUiState(loading = false, chats = sampleInboxRows))
    private val events = mutableListOf<ForwardEvent>()

    private fun show() = compose.setContent {
        TestTheme {
            ForwardScreen(state, onEvent = { event ->
                events += event
                when (event) {
                    is ForwardEvent.Toggle -> state = state.toggled(event.row)
                    ForwardEvent.ChooseSeveral -> state = state.copy(choosing = true)
                    else -> Unit
                }
            })
        }
    }

    /** A row is one node with a description of its own. */
    private fun chat(title: String) = compose.onNodeWithContentDescription(title, substring = true)

    private fun send(count: Int) =
        compose.onNodeWithText(compose.activity.resources.getQuantityString(R.plurals.forward_send_to, count, count))

    @Test
    fun aTapOpensThatConversation() {
        show()
        chat("Dad").performClick()
        assertEquals(listOf<ForwardEvent>(ForwardEvent.Open(dad)), events)
    }

    @Test
    fun aLongPressStartsChoosingSeveral() {
        show()
        chat("Mina Farahani").performTouchInput { longClick() }
        chat("Dad").performClick()
        send(2).assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(listOf(ForwardEvent.Toggle(mina), ForwardEvent.Toggle(dad), ForwardEvent.SendToChosen), events)
    }

    @Test
    fun choosingWithNoneTickedCannotSend() {
        show()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.forward_choose_several)).performClick()
        send(0).assertIsNotEnabled()
    }
}
