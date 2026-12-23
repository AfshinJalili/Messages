package com.afsh.messages.ui.components

import androidx.compose.runtime.Immutable

/**
 * The count badge on each primary destination: unread spam on Library, unread messages on Inbox. [lockedUnread] is
 * the one dot in the navigation's corner for all locked chats together; it never says which or how many.
 */
@Immutable
data class NavCounts(val library: Int = 0, val inbox: Int = 0, val lockedUnread: Boolean = false) {
    fun of(destination: TopDestination): Int = when (destination) {
        TopDestination.INBOX -> inbox
        TopDestination.LIBRARY -> library
        TopDestination.SETTINGS -> 0
    }
}

/** The Inbox count shows only when its setting is on; it is off by default. */
fun navCounts(unreadSpam: Int, unreadMessages: Int, inboxCountShown: Boolean, lockedUnread: Boolean = false) =
    NavCounts(library = unreadSpam, inbox = if (inboxCountShown) unreadMessages else 0, lockedUnread = lockedUnread)
