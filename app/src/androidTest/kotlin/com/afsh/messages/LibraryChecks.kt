package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.components.TopDestination
import com.afsh.messages.ui.inbox.InboxUiState
import com.afsh.messages.ui.inbox.LibraryDestination
import com.afsh.messages.ui.library.LibraryScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 17 · Library: destinations follow the settings, open on tap, and spam carries its unread count. */
@RunWith(AndroidJUnit4::class)
class LibraryChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private fun text(id: Int) = compose.activity.getString(id)

    @Test
    fun destinationsOpenAndKeepTheirTargets() {
        val opened = mutableListOf<LibraryDestination>()
        compose.setContent {
            AfshTheme(dark = false) {
                LibraryScreen(LibraryDestination.entries, unreadSpam = 0, onOpen = { opened += it })
            }
        }
        LibraryDestination.entries.forEach { destination ->
            compose.onNodeWithText(text(destination.label)).assertHeightIsAtLeast(48.dp).performClick()
            compose.onNodeWithText(text(destination.description)).assertExists()
        }
        check(opened == LibraryDestination.entries) { "Opened $opened" }
    }

    /** The inbox's Library tab picks its destinations from the inbox state, through [LibraryDestination.isAvailable]. */
    @Test
    fun unavailableDestinationsAreLeftOut() {
        var state by mutableStateOf(InboxUiState(archiveAvailable = false, recycleBinAvailable = false))
        compose.setContent {
            AfshTheme(dark = false) {
                TestInbox(state, selectedTab = TopDestination.LIBRARY)
            }
        }
        val archive = text(R.string.archived_conversations)
        val recycleBin = text(com.afsh.commons.R.string.recycle_bin)
        compose.onNodeWithText(archive).assertDoesNotExist()
        compose.onNodeWithText(recycleBin).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.starred_messages)).assertExists()
        compose.onNodeWithText(text(R.string.inbox_spam)).assertExists()

        state = state.copy(archiveAvailable = true)
        compose.onNodeWithText(archive).assertExists()
        compose.onNodeWithText(recycleBin).assertDoesNotExist()

        state = state.copy(archiveAvailable = false, recycleBinAvailable = true)
        compose.onNodeWithText(archive).assertDoesNotExist()
        compose.onNodeWithText(recycleBin).assertExists()
    }

    @Test
    fun spamShowsItsCount() {
        compose.setContent {
            AfshTheme(dark = false) {
                LibraryScreen(LibraryDestination.entries, unreadSpam = 7, onOpen = {})
            }
        }
        compose.onNodeWithText(compose.activity.localizedNumber(7)).assertExists()
    }
}
