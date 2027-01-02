package com.afsh.messages.services

import android.app.Service
import android.content.Intent
import com.afsh.commons.helpers.ensureBackgroundThread
import com.klinker.android.send_message.Settings
import com.afsh.messages.helpers.SmsIntentParser
import com.afsh.messages.messaging.sendMessageCompat

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val uri = intent.data
        val addresses = SmsIntentParser.recipients(uri?.scheme, uri?.schemeSpecificPart).orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (addresses.isEmpty() || text.isNullOrEmpty()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val appContext = applicationContext
        ensureBackgroundThread {
            try {
                // sendMessageCompat catches send failures internally and reports them to the user.
                appContext.sendMessageCompat(text, addresses, Settings.DEFAULT_SUBSCRIPTION_ID, emptyList())
            } finally {
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }
}
