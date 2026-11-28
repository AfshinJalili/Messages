package com.afsh.messages.helpers

import android.content.Context
import com.afsh.messages.extensions.config

object ReceiverUtils {

    fun isMessageFilteredOut(context: Context, body: String): Boolean =
        containsBlockedPhrase(context.config.blockedKeywords, body)
}
