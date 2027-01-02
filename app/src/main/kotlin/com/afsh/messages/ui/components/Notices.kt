package com.afsh.messages.ui.components

import android.os.Handler
import android.os.Looper
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * Short messages such as "Chat locked", said in the snackbar of whichever screen is in front. Android draws the app's
 * icon on a toast, which looks odd inside the app itself, so a toast is only for when no screen takes the message.
 * Main thread only.
 */
object Notices {
    private class Notice(val text: String, val long: Boolean) {
        var taken = false
    }

    /** Long enough for a closing screen to give way to the one behind it. */
    private const val SCREEN_WAIT_MS = 3000L

    private val handler = Handler(Looper.getMainLooper())
    private val latest = MutableStateFlow<Notice?>(null)
    private var current: Notice? = null

    /** Says [text] on the screen in front, or on the next one to come within a moment; failing both, runs [toast]. */
    fun say(text: String, long: Boolean, toast: () -> Unit) {
        val notice = Notice(text, long)
        // Posted, so a caller that goes on to close its screen has done so before any screen is asked.
        handler.post {
            current?.takeIf { !it.taken }?.taken = true
            current = notice
            latest.value = notice
        }
        handler.postDelayed({
            if (!notice.taken) {
                notice.taken = true
                toast()
            }
        }, SCREEN_WAIT_MS)
    }

    /** Shows each notice in [host], a new one in place of the last. A screen that is [leaving] lets it pass. */
    suspend fun showIn(host: SnackbarHostState, leaving: () -> Boolean) = latest.collectLatest { notice ->
        if (notice == null || notice.taken || leaving()) return@collectLatest
        notice.taken = true
        host.showSnackbar(notice.text, duration = if (notice.long) SnackbarDuration.Long else SnackbarDuration.Short)
    }
}
