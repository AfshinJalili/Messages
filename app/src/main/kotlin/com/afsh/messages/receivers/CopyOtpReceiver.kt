package com.afsh.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.afsh.commons.extensions.copyToClipboard
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.OTP_CODE
import com.afsh.messages.helpers.THREAD_ID

/** A message notification's Copy code action: copies the one-time code, then clears the notification. */
class CopyOtpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra(OTP_CODE) ?: return
        context.copyToClipboard(code)
        // Through the tray's owner, so the clear is ordered with posts and the next message starts a new alert.
        MessagingEvents.clearConversationNotification(intent.getLongExtra(THREAD_ID, 0L))
    }
}
