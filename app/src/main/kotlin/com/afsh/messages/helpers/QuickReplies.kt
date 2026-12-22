package com.afsh.messages.helpers

import android.content.Context
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import kotlinx.serialization.builtins.serializer

internal const val QUICK_REPLIES = "quick_replies"

/** Texts ready to send, in the composer's sheet and under a notification. Starts with a few in the app's language. */
var Context.quickReplies: List<String>
    get() = if (config.hasStored(QUICK_REPLIES)) {
        config.storedList(QUICK_REPLIES, String.serializer())
    } else {
        listOf(R.string.quick_reply_1, R.string.quick_reply_2, R.string.quick_reply_3).map(::getString)
    }
    set(value) = config.storeList(QUICK_REPLIES, String.serializer(), value)
